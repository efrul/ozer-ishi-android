"""Rough check for javac flow errors in lambdas/anonymous classes: captured locals that are not effectively final."""
import sys, os
import tree_sitter_java as tsj
from tree_sitter import Language, Parser

LANG = Language(tsj.language())
parser = Parser(LANG)

class Var:
    def __init__(self, name, kind, has_init, node):
        self.name, self.kind, self.has_init, self.node = name, kind, has_init, node
        self.assigns = 0
        self.incdec = False
        self.captures = []

class Scope:
    def __init__(self, level):
        self.vars = {}
        self.level = level

def text(n, src):
    return src[n.start_byte:n.end_byte].decode('utf-8')

def check(path):
    src = open(path, 'rb').read()
    tree = parser.parse(src)
    all_vars = []
    errors = []
    if tree.root_node.has_error:
        # find first error node
        def find_err(n):
            if n.type == 'ERROR' or n.is_missing:
                return n
            for c in n.children:
                e = find_err(c)
                if e: return e
        e = find_err(tree.root_node)
        errors.append('%s:%d: PARSE ERROR near %r' % (path, e.start_point[0] + 1, text(e, src)[:60]))

    def declare(scopes, name_node, kind, has_init):
        v = Var(text(name_node, src), kind, has_init, name_node)
        scopes[-1].vars[v.name] = v
        all_vars.append(v)
        return v

    def resolve(scopes, name):
        for s in reversed(scopes):
            if name in s.vars:
                return s.vars[name], s
        return None, None

    def use(scopes, n, level):
        v, s = resolve(scopes, text(n, src))
        if v is not None and s.level < level:
            v.captures.append(n)

    def walk(n, scopes, level):
        t = n.type
        if t in ('marker_annotation', 'annotation', 'line_comment', 'block_comment', 'labeled_statement_label'):
            return
        if t in ('class_body', 'enum_body', 'interface_body'):
            # new capture boundary; members (fields) are not locals of enclosing scopes
            inner = scopes + [Scope(level + 1)]
            for c in n.children:
                walk(c, inner, level + 1)
            return
        if t in ('method_declaration', 'constructor_declaration', 'compact_constructor_declaration'):
            sc = scopes + [Scope(level)]
            for c in n.children:
                if c.type == 'formal_parameters':
                    for p in c.children:
                        if p.type in ('formal_parameter', 'spread_parameter'):
                            nm = p.child_by_field_name('name')
                            if nm is None:
                                for q in p.children:
                                    if q.type == 'variable_declarator':
                                        nm = q.child_by_field_name('name')
                            if nm is not None:
                                declare(sc, nm, 'param', True)
                elif c.type in ('block', 'constructor_body'):
                    walk(c, sc, level)
            return
        if t == 'lambda_expression':
            sc = scopes + [Scope(level + 1)]
            params = n.child_by_field_name('parameters')
            if params is not None:
                if params.type == 'identifier':
                    declare(sc, params, 'param', True)
                else:
                    for p in params.children:
                        if p.type == 'identifier':
                            declare(sc, p, 'param', True)
                        elif p.type in ('formal_parameter', 'spread_parameter'):
                            nm = p.child_by_field_name('name')
                            if nm is not None:
                                declare(sc, nm, 'param', True)
            body = n.child_by_field_name('body')
            if body is not None:
                walk(body, sc, level + 1)
            return
        if t == 'block' or t == 'switch_block' or t == 'constructor_body':
            sc = scopes + [Scope(level)]
            for c in n.children:
                walk(c, sc, level)
            return
        if t == 'for_statement':
            sc = scopes + [Scope(level)]
            for c in n.children:
                walk(c, sc, level)
            return
        if t == 'enhanced_for_statement':
            value = n.child_by_field_name('value')
            if value is not None:
                walk(value, scopes, level)
            sc = scopes + [Scope(level)]
            nm = n.child_by_field_name('name')
            if nm is not None:
                declare(sc, nm, 'param', True)
            body = n.child_by_field_name('body')
            if body is not None:
                walk(body, sc, level)
            return
        if t == 'catch_clause':
            sc = scopes + [Scope(level)]
            for c in n.children:
                if c.type == 'catch_formal_parameter':
                    nm = c.child_by_field_name('name')
                    if nm is not None:
                        declare(sc, nm, 'param', True)
                else:
                    walk(c, sc, level)
            return
        if t == 'try_with_resources_statement':
            sc = scopes + [Scope(level)]
            for c in n.children:
                walk(c, sc, level)
            return
        if t == 'resource':
            nm = n.child_by_field_name('name')
            val = n.child_by_field_name('value')
            if val is not None:
                walk(val, scopes, level)
            if nm is not None:
                declare(scopes, nm, 'param', True)
            elif n.named_child_count == 1 and n.named_children[0].type == 'identifier':
                use(scopes, n.named_children[0], level)
            return
        if t == 'local_variable_declaration':
            for c in n.children:
                if c.type == 'variable_declarator':
                    val = c.child_by_field_name('value')
                    if val is not None:
                        walk(val, scopes, level)
                    nm = c.child_by_field_name('name')
                    declare(scopes, nm, 'local', val is not None)
            return
        if t == 'field_declaration':
            for c in n.children:
                if c.type == 'variable_declarator':
                    val = c.child_by_field_name('value')
                    if val is not None:
                        walk(val, scopes, level)
            return
        if t == 'assignment_expression':
            left = n.child_by_field_name('left')
            right = n.child_by_field_name('right')
            op = n.child_by_field_name('operator')
            if left is not None and left.type == 'identifier':
                v, s = resolve(scopes, text(left, src))
                if v is not None:
                    v.assigns += 1
                    if s.level < level:
                        v.captures.append(left)
                    if op is not None and text(op, src) != '=':
                        pass
            elif left is not None:
                walk(left, scopes, level)
            if right is not None:
                walk(right, scopes, level)
            return
        if t == 'update_expression':
            for c in n.children:
                if c.type == 'identifier':
                    v, s = resolve(scopes, text(c, src))
                    if v is not None:
                        v.incdec = True
                        if s.level < level:
                            v.captures.append(c)
                else:
                    walk(c, scopes, level)
            return
        if t == 'field_access':
            obj = n.child_by_field_name('object')
            if obj is not None:
                walk(obj, scopes, level)
            return
        if t == 'method_invocation':
            obj = n.child_by_field_name('object')
            if obj is not None:
                walk(obj, scopes, level)
            args = n.child_by_field_name('arguments')
            if args is not None:
                walk(args, scopes, level)
            return
        if t == 'method_reference':
            first = n.children[0] if n.children else None
            if first is not None and first.type == 'identifier':
                v, s = resolve(scopes, text(first, src))  # receiver evaluated eagerly: no capture rule
            elif first is not None:
                walk(first, scopes, level)
            return
        if t in ('break_statement', 'continue_statement'):
            return
        if t == 'labeled_statement':
            for c in n.children[1:]:
                walk(c, scopes, level)
            return
        if t == 'identifier':
            use(scopes, n, level)
            return
        for c in n.children:
            walk(c, scopes, level)

    walk(tree.root_node, [Scope(0)], 0)
    for v in all_vars:
        if not v.captures:
            continue
        line = v.captures[0].start_point[0] + 1
        dline = v.node.start_point[0] + 1
        if v.incdec:
            errors.append('%s:%d: captured %r is incremented (declared line %d)' % (path, line, v.name, dline))
        elif v.kind == 'param' or v.has_init:
            if v.assigns > 0:
                errors.append('%s:%d: captured %r is reassigned (declared line %d)' % (path, line, v.name, dline))
        else:
            if v.assigns > 1:
                errors.append('%s:%d: MAYBE captured %r assigned %d times without initializer (declared line %d)' % (path, line, v.name, v.assigns, dline))
    return errors

if __name__ == '__main__':
    out = []
    for root in sys.argv[1:]:
        for d, _, fs in os.walk(root):
            for f in sorted(fs):
                if f.endswith('.java'):
                    out += check(os.path.join(d, f))
    print('\n'.join(out) if out else 'no capture problems found')

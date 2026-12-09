"""Rough javac flow check: non-void methods whose body can complete normally (missing return)."""
import sys, os
import tree_sitter_java as tsj
from tree_sitter import Language, Parser
parser = Parser(Language(tsj.language()))

def txt(n, src):
    return src[n.start_byte:n.end_byte].decode('utf-8')

def stmts(block):
    return [c for c in block.named_children if c.type not in ('line_comment', 'block_comment')]

def has_break(n, src, depth=0):
    # break that targets this loop/switch (unlabeled, not inside nested loop/switch)
    for c in n.named_children:
        if c.type == 'break_statement' and c.named_child_count == 0:
            return True
        if c.type in ('for_statement', 'enhanced_for_statement', 'while_statement', 'do_statement', 'switch_expression', 'switch_statement', 'lambda_expression', 'class_body'):
            continue
        if has_break(c, src):
            return True
    return False

def completes(n, src):
    """True if statement n can complete normally (approximation of JLS 14.22)."""
    t = n.type
    if t in ('return_statement', 'throw_statement'):
        return False
    if t == 'block':
        for s in stmts(n):
            if not completes(s, src):
                return False
        return True
    if t == 'if_statement':
        cons = n.child_by_field_name('consequence')
        alt = n.child_by_field_name('alternative')
        if alt is None:
            return True
        return completes(cons, src) or completes(alt, src)
    if t in ('while_statement', 'for_statement'):
        cond = n.child_by_field_name('condition')
        if t == 'for_statement' and cond is None:
            return has_break(n, src)
        if cond is not None and txt(cond, src).strip('() ') == 'true':
            return has_break(n, src)
        return True
    if t == 'do_statement':
        return True
    if t == 'try_statement' or t == 'try_with_resources_statement':
        body = n.child_by_field_name('body')
        fin = None
        catches = []
        for c in n.named_children:
            if c.type == 'catch_clause':
                catches.append(c)
            if c.type == 'finally_clause':
                fin = c
        if fin is not None:
            fb = [c for c in fin.named_children if c.type == 'block'][0]
            if not completes(fb, src):
                return False
        if completes(body, src):
            return True
        for c in catches:
            cb = c.child_by_field_name('body')
            if cb is None:
                cb = [x for x in c.named_children if x.type == 'block'][0]
            if completes(cb, src):
                return True
        return False
    if t == 'switch_expression' or t == 'switch_statement':
        body = n.child_by_field_name('body')
        if body is None:
            return True
        text_ = txt(body, src)
        has_default = 'default' in text_
        if not has_default:
            return True
        if has_break(body, src):
            return True
        groups = [c for c in body.named_children if c.type in ('switch_block_statement_group', 'switch_rule')]
        if not groups:
            return True
        last = groups[-1]
        if last.type == 'switch_rule':
            for g in groups:
                b = g.named_children[-1]
                if b.type == 'block' and completes(b, src):
                    return True
                if b.type == 'expression_statement':
                    return True
            return False
        st = [c for c in last.named_children if c.type != 'switch_label']
        if not st:
            return True
        return completes(st[-1], src)
    if t == 'synchronized_statement':
        b = [c for c in n.named_children if c.type == 'block'][0]
        return completes(b, src)
    if t == 'labeled_statement':
        return True
    if t == 'expression_statement':
        e = n.named_children[0] if n.named_children else None
        return True
    return True

def check(path):
    src = open(path, 'rb').read()
    tree = parser.parse(src)
    out = []
    def walk(n):
        if n.type == 'method_declaration':
            typ = n.child_by_field_name('type')
            body = n.child_by_field_name('body')
            if typ is not None and body is not None and txt(typ, src) != 'void':
                if completes(body, src):
                    nm = n.child_by_field_name('name')
                    out.append('%s:%d: method %s may lack a return' % (path, n.start_point[0] + 1, txt(nm, src)))
        if n.type == 'lambda_expression':
            body = n.child_by_field_name('body')
            if body is not None and body.type == 'block':
                # lambdas returning values: a block with some 'return x;' must not complete normally
                def returns_value(b):
                    for c in b.named_children:
                        if c.type == 'return_statement' and c.named_child_count > 0:
                            return True
                        if c.type in ('lambda_expression', 'class_body'):
                            continue
                        if returns_value(c):
                            return True
                    return False
                if returns_value(body) and completes(body, src):
                    out.append('%s:%d: value lambda may lack a return' % (path, n.start_point[0] + 1))
        for c in n.children:
            walk(c)
    walk(tree.root_node)
    return out

if __name__ == '__main__':
    res = []
    for root in sys.argv[1:]:
        for d, _, fs in os.walk(root):
            for f in sorted(fs):
                if f.endswith('.java'):
                    res += check(os.path.join(d, f))
    print('\n'.join(res) if res else 'no missing returns found')

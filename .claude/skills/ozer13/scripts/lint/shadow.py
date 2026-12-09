"""Rough javac check: a local variable redeclared while an outer one of the same name is still in scope (same method)."""
import sys
import tree_sitter_java as tsj
from tree_sitter import Language, Parser
parser = Parser(Language(tsj.language()))

def names_declared(n, src):
    out = []
    if n.type == 'local_variable_declaration':
        for c in n.named_children:
            if c.type == 'variable_declarator':
                nm = c.child_by_field_name('name')
                out.append(src[nm.start_byte:nm.end_byte].decode())
    elif n.type in ('formal_parameter', 'catch_formal_parameter', 'enhanced_for_statement'):
        nm = n.child_by_field_name('name')
        if nm is not None:
            out.append(src[nm.start_byte:nm.end_byte].decode())
    return out

def check(path):
    src = open(path, 'rb').read()
    tree = parser.parse(src)
    problems = []
    def walk_method(body, scope_stack):
        # scope_stack: list of sets
        for c in body.named_children:
            visit(c, scope_stack)
    def visit(n, stack):
        if n.type in ('class_body', 'lambda_expression', 'method_declaration', 'constructor_declaration', 'interface_body', 'enum_body'):
            # new independent scope (lambdas cannot shadow either, but keep simple: lambdas inherit)
            if n.type == 'lambda_expression':
                new = stack + [set()]
                for c in n.named_children: visit(c, new)
                return
            new = [set()]
            if n.type in ('method_declaration', 'constructor_declaration'):
                params = n.child_by_field_name('parameters')
                if params is not None:
                    for p in params.named_children:
                        for nm in names_declared(p, src): new[-1].add(nm)
            for c in n.named_children:
                if c.type in ('formal_parameters',): continue
                visit(c, new)
            return
        if n.type in ('block', 'for_statement', 'enhanced_for_statement', 'catch_clause', 'switch_block_statement_group', 'try_with_resources_statement'):
            new = stack + [set()]
            if n.type == 'enhanced_for_statement':
                for nm in names_declared(n, src):
                    if any(nm in s for s in stack): problems.append((n.start_point[0] + 1, nm))
                    new[-1].add(nm)
            for c in n.named_children: visit(c, new)
            return
        decl = names_declared(n, src) if n.type in ('local_variable_declaration', 'catch_formal_parameter') else []
        for nm in decl:
            if stack and any(nm in s for s in stack):
                problems.append((n.start_point[0] + 1, nm))
        for c in n.named_children:
            visit(c, stack)
        for nm in decl:
            if stack: stack[-1].add(nm)
    visit(tree.root_node, [set()])
    return problems

for f in sys.argv[1:]:
    ps = check(f)
    print(f.split('/')[-1], 'no shadowing found' if not ps else ps)

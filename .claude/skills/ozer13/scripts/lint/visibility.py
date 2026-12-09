# בדיקת נראות בין חבילות (heuristic, regex): ui/sys/core הן חבילות שונות, ומה שנקרא מחבילה אחרת חייב להיות public.
# הפעלה: python3 -I visibility.py <תיקיית java>   (מודפס "issues N"; התראת שווא ידועה - ראו check.sh)
import os, re, sys
root = sys.argv[1]
files = {}
for d, _, fs in os.walk(root):
    for f in fs:
        if f.endswith('.java'):
            p = os.path.join(d, f)
            src = open(p, encoding='utf-8').read()
            m = re.search(r'^package\s+([\w.]+);', src, re.M)
            files[f[:-5]] = (m.group(1) if m else '', src, p)
def body_of(src, start):
    i = src.index('{', start) + 1; depth = 1; j = i
    while depth:
        if src[j] == '{': depth += 1
        elif src[j] == '}': depth -= 1
        j += 1
    return src[i:j-1]
# Build class -> members map for top-level classes and nested classes (Outer.Inner and Inner)
classes = {}
for cname, (pkg, src, p) in files.items():
    for cm in re.finditer(r'\b(class|interface|enum)\s+(\w+)', src):
        kind, name = cm.group(1), cm.group(2)
        try:
            b = body_of(src, cm.end())
        except Exception:
            continue
        # strip nested class bodies crudely: keep depth-0 lines only
        out = []; depth = 0
        for ch in b:
            if ch == '{': depth += 1
            if depth == 0: out.append(ch)
            if ch == '}': depth -= 1
        flat = ''.join(out)
        mem = {}
        for mm in re.finditer(r'((?:(?:public|protected|private|static|final|synchronized|abstract|volatile|transient|native|default)\s+)*)(?:<[^>]+>\s+)?([\w<>\[\],.?]+(?:\s*<[^;(){}]*>)?)\s+(\w+)\s*(\(|=|;|,)', flat):
            mods = mm.group(1).split(); name2 = mm.group(3)
            if mm.group(2) in ('return', 'new', 'else', 'throw', 'package', 'import', 'case'):
                continue
            vis = 'public' if ('public' in mods or kind == 'interface') else 'protected' if 'protected' in mods else 'private' if 'private' in mods else 'package'
            mem.setdefault(name2, set()).add(vis)
            if mm.group(4) in ('=', ','):
                # additional declarators on same statement
                stmt = flat[mm.end():flat.find(';', mm.end())]
                for ex in re.findall(r',\s*(\w+)\s*(?:=|$)', stmt):
                    mem.setdefault(ex, set()).add(vis)
        classes.setdefault(name, []).append((pkg, mem, kind))
known = set(classes)
issues = 0
for cname, (pkg, src, p) in files.items():
    # variable name -> type
    vars_ = {}
    for vm in re.finditer(r'\b([A-Z]\w*)(?:\.([A-Z]\w*))?(?:<[^>]*>)?\s+(\w+)\s*[;=,)]', src):
        t = vm.group(2) or vm.group(1)
        if t in known:
            vars_.setdefault(vm.group(3), set()).add(t)
    for am in re.finditer(r'\b([a-z]\w*)\.(\w+)\b', src):
        v, mname = am.group(1), am.group(2)
        if v not in vars_:
            continue
        for t in vars_[v]:
            for (tpkg, mem, kind) in classes[t]:
                if tpkg == pkg:
                    continue
                vis = mem.get(mname)
                if vis is None:
                    continue
                if not (vis & {'public', 'protected'}):
                    issues += 1
                    line = src[:am.start()].count('\n') + 1
                    print(os.path.relpath(p, root) + ':' + str(line), v + '(' + t + ').' + mname, vis)
print('issues', issues)

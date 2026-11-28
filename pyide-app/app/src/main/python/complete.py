import jedi

def complete(source, line, col):
    try:
        script = jedi.Script(code=source, path="main.py")
        comps = script.complete(int(line), int(col))
        rows = []
        for c in comps[:25]:
            rows.append(c.name + "\x01" + (c.complete or "") + "\x01" + (c.type or ""))
        return "\n".join(rows)
    except Exception:
        return ""

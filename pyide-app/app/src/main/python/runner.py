import sys, traceback

def run_code(code, cb):
    class _Out:
        def write(self, s):
            try:
                cb.append(str(s))
            except Exception:
                pass
        def flush(self):
            pass
    old_o, old_e = sys.stdout, sys.stderr
    sys.stdout = _Out()
    sys.stderr = sys.stdout
    try:
        g = {"__name__": "__main__"}
        exec(compile(code, "<main>", "exec"), g)
    except SystemExit:
        pass
    except Exception:
        traceback.print_exc()
    finally:
        sys.stdout, sys.stderr = old_o, old_e

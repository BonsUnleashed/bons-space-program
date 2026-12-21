"""JVM classfile patcher (stdlib-only).

Patch 1 (architectury EventFactory.invokeMethod): replace body
  MethodHandles.lookup().unreflect(m).bindTo(l).invokeWithArguments(a)
with
  try { return method.invoke(listener, args); }
  catch (InvocationTargetException e) { throw e.getCause(); }

Patch 2 (BTC LocateplayerblowerProcedure.execute 7-arg): prepend
  if (!(entity instanceof Player)) return;
"""
import struct, sys

u1 = lambda b, o: b[o]
u2 = lambda b, o: struct.unpack_from('>H', b, o)[0]
u4 = lambda b, o: struct.unpack_from('>I', b, o)[0]
p2 = lambda v: struct.pack('>H', v)
p4 = lambda v: struct.pack('>I', v)

CP_SIZES = {7:2, 8:2, 16:2, 19:2, 20:2, 15:3, 3:4, 4:4, 9:4, 10:4, 11:4, 12:4, 17:4, 18:4, 5:8, 6:8}

class ClassFile:
    def __init__(self, data):
        self.data = data
        assert u4(data, 0) == 0xCAFEBABE
        self.minor, self.major = u2(data, 4), u2(data, 6)
        n = u2(data, 8)
        self.cp = [None]  # 1-indexed
        o = 10
        i = 1
        while i < n:
            tag = data[o]
            if tag == 1:
                ln = u2(data, o+1)
                self.cp.append(('utf8', data[o+3:o+3+ln]))
                o += 3 + ln
            else:
                sz = CP_SIZES[tag]
                self.cp.append((tag, data[o+1:o+1+sz]))
                o += 1 + sz
            i += 1
            if tag in (5, 6):
                self.cp.append(None)  # phantom slot
                i += 1
        self.body_off = o  # access_flags onward
        # walk to methods
        p = o
        p += 6  # access, this, super
        p += 2 + 2 * u2(data, p+6-6+6)  # nope — compute properly below
        # redo walk properly
        p = o + 6
        ifc = u2(data, p); p += 2 + 2*ifc
        self.fields_off = p
        fc = u2(data, p); p += 2
        for _ in range(fc):
            p = self._skip_member(p)
        self.methods_off = p
        mc = u2(data, p); p += 2
        self.methods = []  # (name, desc, start, end)
        for _ in range(mc):
            start = p
            name = self.utf(u2(data, p+2))
            desc = self.utf(u2(data, p+4))
            p = self._skip_member(p)
            self.methods.append((name, desc, start, p))
        self.tail_off = p  # class attributes

    def _skip_member(self, p):
        d = self.data
        p += 6
        ac = u2(d, p); p += 2
        for _ in range(ac):
            alen = u4(d, p+2)
            p += 6 + alen
        return p

    def utf(self, idx):
        e = self.cp[idx]
        return e[1].decode('utf-8', 'replace') if e and e[0] == 'utf8' else None

    def find_utf(self, s):
        bs = s.encode()
        for i, e in enumerate(self.cp):
            if e and e[0] == 'utf8' and e[1] == bs:
                return i
        return None

    def find_class(self, name):
        for i, e in enumerate(self.cp):
            if e and e[0] == 7 and self.utf(u2(e[1], 0)) == name:
                return i
        return None

    # --- append helpers (work on a list of new raw entries) ---
    def cp_count(self):
        return len(self.cp)  # includes index 0 and phantom slots

    def build(self, new_entries, method_replacements):
        """new_entries: list of ('utf8', bytes) or (tag, payload-bytes).
        method_replacements: {(name, desc): new_member_bytes}"""
        d = self.data
        out = bytearray()
        out += d[0:8]
        out += p2(self.cp_count() + len(new_entries))
        # original cp bytes
        out += d[10:self.body_off]
        for e in new_entries:
            if e[0] == 'utf8':
                out += bytes([1]) + p2(len(e[1])) + e[1]
            else:
                out += bytes([e[0]]) + e[1]
        # body up to methods, then methods with replacement
        out += d[self.body_off:self.methods_off]
        out += p2(len(self.methods))
        for name, desc, s, e in self.methods:
            rep = method_replacements.get((name, desc))
            out += rep if rep is not None else d[s:e]
        out += d[self.tail_off:]
        return bytes(out)


def parse_code_attr(cf, mstart, mend):
    """Return dict with parts of the method's Code attribute + method header info."""
    d = cf.data
    p = mstart
    access, name_i, desc_i = u2(d, p), u2(d, p+2), u2(d, p+4)
    p += 6
    ac = u2(d, p); p += 2
    attrs = []
    code = None
    for _ in range(ac):
        aname = cf.utf(u2(d, p))
        alen = u4(d, p+2)
        body = d[p+6:p+6+alen]
        attrs.append((aname, u2(d, p), body))
        p += 6 + alen
    for aname, anidx, body in attrs:
        if aname == 'Code':
            max_stack, max_locals = u2(body, 0), u2(body, 2)
            clen = u4(body, 4)
            codeb = body[8:8+clen]
            q = 8 + clen
            etc = u2(body, q); q += 2
            etab = []
            for _ in range(etc):
                etab.append(struct.unpack_from('>HHHH', body, q)); q += 8
            cac = u2(body, q); q += 2
            cattrs = []
            for _ in range(cac):
                caname = cf.utf(u2(body, q))
                calen = u4(body, q+2)
                cattrs.append((caname, u2(body, q), body[q+6:q+6+calen]))
                q += 6 + calen
            code = dict(max_stack=max_stack, max_locals=max_locals, code=codeb,
                        etab=etab, cattrs=cattrs)
    return dict(access=access, name_i=name_i, desc_i=desc_i, attrs=attrs, code=code)


def build_member(m, new_code_body):
    """Rebuild method bytes replacing the Code attribute body (keeps other attrs)."""
    out = bytearray()
    out += p2(m['access']) + p2(m['name_i']) + p2(m['desc_i'])
    out += p2(len(m['attrs']))
    for aname, anidx, body in m['attrs']:
        if aname == 'Code':
            out += p2(anidx) + p4(len(new_code_body)) + new_code_body
        else:
            out += p2(anidx) + p4(len(body)) + body
    return bytes(out)


def build_code_body(max_stack, max_locals, code, etab, cattrs_bytes_list):
    out = bytearray()
    out += p2(max_stack) + p2(max_locals) + p4(len(code)) + code
    out += p2(len(etab))
    for e in etab:
        out += struct.pack('>HHHH', *e)
    out += p2(len(cattrs_bytes_list))
    for cb in cattrs_bytes_list:
        out += cb
    return bytes(out)


# ---------- StackMapTable ----------
def parse_smt(body):
    """body = attribute payload (u2 count + entries). Return list of frames as dicts."""
    cnt = u2(body, 0)
    o = 2
    frames = []
    for _ in range(cnt):
        tag = body[o]; o += 1
        if tag <= 63:
            frames.append(dict(kind='same', delta=tag, vtis=[], extra=b''))
        elif tag <= 127:
            vti, o = parse_vti(body, o)
            frames.append(dict(kind='same1', delta=tag-64, vtis=[vti], extra=b''))
        elif tag == 247:
            delta = u2(body, o); o += 2
            vti, o = parse_vti(body, o)
            frames.append(dict(kind='same1', delta=delta, vtis=[vti], extra=b''))
        elif 248 <= tag <= 250:
            delta = u2(body, o); o += 2
            frames.append(dict(kind='chop', delta=delta, k=251-tag, vtis=[], extra=b''))
        elif tag == 251:
            delta = u2(body, o); o += 2
            frames.append(dict(kind='same', delta=delta, vtis=[], extra=b''))
        elif 252 <= tag <= 254:
            delta = u2(body, o); o += 2
            vtis = []
            for _ in range(tag-251):
                vti, o = parse_vti(body, o)
                vtis.append(vti)
            frames.append(dict(kind='append', delta=delta, vtis=vtis, extra=b''))
        elif tag == 255:
            delta = u2(body, o); o += 2
            nl = u2(body, o); o += 2
            locs = []
            for _ in range(nl):
                vti, o = parse_vti(body, o)
                locs.append(vti)
            ns = u2(body, o); o += 2
            stk = []
            for _ in range(ns):
                vti, o = parse_vti(body, o)
                stk.append(vti)
            frames.append(dict(kind='full', delta=delta, locals=locs, stack=stk, vtis=[], extra=b''))
        else:
            raise ValueError(f'smt tag {tag}')
    assert o == len(body), (o, len(body))
    return frames

def parse_vti(b, o):
    t = b[o]; o += 1
    if t in (7, 8):
        v = u2(b, o); o += 2
        return (t, v), o
    return (t, None), o

def emit_vti(vti, shift):
    t, v = vti
    if t == 7:
        return bytes([7]) + p2(v)
    if t == 8:
        return bytes([8]) + p2(v + shift)  # Uninitialized offset shifts with code
    return bytes([t])

def emit_smt(frames, shift):
    out = bytearray()
    out += p2(len(frames))
    for f in frames:
        d = f['delta']
        if f['kind'] == 'same':
            out += bytes([d]) if d <= 63 else bytes([251]) + p2(d)
        elif f['kind'] == 'same1':
            if d <= 63:
                out += bytes([64+d])
            else:
                out += bytes([247]) + p2(d)
            out += emit_vti(f['vtis'][0], shift)
        elif f['kind'] == 'chop':
            out += bytes([251-f['k']]) + p2(d)
        elif f['kind'] == 'append':
            out += bytes([251+len(f['vtis'])]) + p2(d)
            for v in f['vtis']:
                out += emit_vti(v, shift)
        elif f['kind'] == 'full':
            out += bytes([255]) + p2(d) + p2(len(f['locals']))
            for v in f['locals']:
                out += emit_vti(v, shift)
            out += p2(len(f['stack']))
            for v in f['stack']:
                out += emit_vti(v, shift)
    return bytes(out)

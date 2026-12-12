#!/usr/bin/env python3
"""Exercise the shipped localization regex with ICU4C, not JDK Pattern.
Requires a system ICU4C library. Exit 2 means not run, not success.
No Android API / APK / physical Samsung device is exercised by this script.
"""
from pathlib import Path
import ctypes as C
import ctypes.util
import json
import re
import sys
import xml.etree.ElementTree as ET

R=Path(__file__).resolve().parents[1]
source=(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/UiText.kt').read_text(encoding='utf-8')
literal=re.search(r'private val placeholder\s*=\s*Regex\(("(?:\\.|[^"\\])*")\)', source)
if not literal:
    raise SystemExit('FAIL: production placeholder definition not found')
fixed=json.loads(literal.group(1))
assert fixed==r'\{[0-9]+\}', repr(fixed)
libname=ctypes.util.find_library('icui18n')
if not libname:
    print('NON EXECUTE: system ICU4C unavailable. JDK regex is not a substitute.'); sys.exit(2)
lib=C.CDLL(libname)
class ParseError(C.Structure):
    _fields_=[('line',C.c_int32),('offset',C.c_int32),('pre',C.c_uint16*16),('post',C.c_uint16*16)]

def load(name):
    for suffix in ['']+['_'+str(n) for n in range(100,49,-1)]:
        try: return getattr(lib,name+suffix)
        except AttributeError: pass
    raise RuntimeError('ICU entry unavailable: '+name)

op=load('uregex_openC');op.restype=C.c_void_p
op.argtypes=[C.c_char_p,C.c_uint32,C.POINTER(ParseError),C.POINTER(C.c_int32)]
cl=load('uregex_close');cl.argtypes=[C.c_void_p];cl.restype=None
nm=load('u_errorName');nm.argtypes=[C.c_int32];nm.restype=C.c_char_p
settext=load('uregex_setText');settext.argtypes=[C.c_void_p,C.POINTER(C.c_uint16),C.c_int32,C.POINTER(C.c_int32)]
find=load('uregex_find');find.argtypes=[C.c_void_p,C.c_int32,C.POINTER(C.c_int32)];find.restype=C.c_int8

def compile_regex(pattern):
    error=C.c_int32(0);pe=ParseError()
    handle=op(pattern.encode('utf-8'),32,C.byref(pe),C.byref(error))
    return handle,error,pe

old=r'\{[0-9]+}'
h,e,p=compile_regex(old)
try:
    assert e.value>0, 'Original malformed expression unexpectedly accepted'
    print('REPRODUCED original:',repr(old),'->',nm(e.value).decode(), 'offset',p.offset)
finally:
    if h: cl(h)
h,e,p=compile_regex(fixed)
try:
    assert h and e.value<=0, nm(e.value)
    print('FIXED production:',repr(fixed),'->',nm(e.value).decode())
    for value, expected in [('{0}',True),('x {12} y',True),('{}',False),('{abc}',False),('0}',False),('{0',False),('écran',False)]:
        data=value.encode('utf-16-le');chars=(C.c_uint16*(len(data)//2)).from_buffer_copy(data)
        error=C.c_int32(0)
        settext(h,chars,len(chars),C.byref(error))
        got=bool(find(h,0,C.byref(error)))
        assert error.value<=0 and got==expected,(value,got,error.value)
    print('PASS: ICU placeholder positive and negative matching cases')
finally:
    if h: cl(h)

xml=ET.parse(R/'TaskbarTouch-Android/app/src/main/res/values/legacy_strings.xml').getroot()
items=xml.find("string-array[@name='legacy_source']")
count=0
for node in items:
    label=(node.text or '').replace("\\'", "'").replace('\\n','\n').replace('\\"','"')
    if not re.search(fixed,label):continue
    parts=re.split(fixed,label)
    def quote(value): return '\\Q'+value.replace('\\E','\\E\\\\E\\Q')+'\\E'
    template='^'+'(.*?)'.join(quote(part) for part in parts)+'$'
    handle,error,pe=compile_regex(template)
    try: assert handle and error.value<=0,(label,nm(error.value),pe.offset)
    finally:
        if handle:cl(handle)
    count+=1
print(f'PASS: all {count} generated patterns from actual resource templates compile on {libname}.')
print('ICU library test only. Full Android build and on-device validation NOT performed.')

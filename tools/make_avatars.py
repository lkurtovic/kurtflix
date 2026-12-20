import cairocffi as cairo, math, sys, os, random
S = 320
LW = 5.5
INK = (0.08,0.07,0.09)
def hexc(h): h=h.lstrip('#'); return tuple(int(h[i:i+2],16)/255 for i in (0,2,4))
def darker(c,f=0.78): return tuple(x*f for x in c)
def lighter(c,f=0.3): return tuple(x+(1-x)*f for x in c)
def rrect(cr,x,y,w,h,r):
    cr.new_sub_path()
    cr.arc(x+w-r,y+r,r,-math.pi/2,0); cr.arc(x+w-r,y+h-r,r,0,math.pi/2)
    cr.arc(x+r,y+h-r,r,math.pi/2,math.pi); cr.arc(x+r,y+r,r,math.pi,1.5*math.pi); cr.close_path()
def ink(cr, col, lw=LW):
    cr.set_source_rgb(*col); cr.fill_preserve(); cr.set_source_rgb(*INK); cr.set_line_width(lw)
    cr.set_line_join(cairo.LINE_JOIN_ROUND); cr.set_line_cap(cairo.LINE_CAP_ROUND); cr.stroke()
def line(cr, pts, lw=LW, col=INK):
    cr.move_to(*pts[0])
    for p in pts[1:]: cr.line_to(*p)
    cr.set_source_rgb(*col); cr.set_line_width(lw); cr.set_line_cap(cairo.LINE_CAP_ROUND); cr.set_line_join(cairo.LINE_JOIN_ROUND); cr.stroke()
GOLD=hexc('#F7C23B')

CX, CY = 160, 170
def head_path(cr, m=None):
    w = (m or {}).get('w', 1.0)
    cr.move_to(CX-90*w, CY-30)
    cr.curve_to(CX-92*w, CY-112, CX+92*w, CY-112, CX+90*w, CY-30)
    cr.curve_to(CX+92*w, CY+30, CX+80*w, CY+82, CX, CY+92)
    cr.curve_to(CX-80*w, CY+82, CX-92*w, CY+30, CX-90*w, CY-30); cr.close_path()

def ears_back(cr, fur, inner, m):
    k = m['ears']; ec = hexc(m.get('ear_col', m['fur']))
    for s in (-1,1):
        if k=='pointy':
            cr.move_to(CX+s*30, CY-84); cr.line_to(CX+s*92, CY-146); cr.line_to(CX+s*92, CY-40); cr.close_path(); ink(cr, ec)
            cr.move_to(CX+s*46, CY-82); cr.line_to(CX+s*84, CY-124); cr.line_to(CX+s*84, CY-58); cr.close_path(); cr.set_source_rgb(*inner); cr.fill()
        elif k=='big':   # corgi / bat ears
            cr.move_to(CX+s*26, CY-80); cr.curve_to(CX+s*60, CY-170, CX+s*120, CY-170, CX+s*104, CY-30); cr.close_path(); ink(cr, ec)
            cr.move_to(CX+s*44, CY-80); cr.curve_to(CX+s*66, CY-145, CX+s*104, CY-145, CX+s*94, CY-50); cr.close_path(); cr.set_source_rgb(*inner); cr.fill()

def ears_front(cr, fur, m):
    k = m['ears']; ec = hexc(m.get('ear_col', m['fur']))
    for s in (-1,1):
        if k=='floppy':
            cr.move_to(CX+s*62, CY-88); cr.curve_to(CX+s*120, CY-96, CX+s*128, CY-10, CX+s*118, CY+44)
            cr.curve_to(CX+s*110, CY+70, CX+s*84, CY+60, CX+s*82, CY+30); cr.curve_to(CX+s*80, CY-20, CX+s*74, CY-60, CX+s*62, CY-88); cr.close_path()
            ink(cr, ec)
        elif k=='fold':   # small folded tips (pug / bulldog)
            cr.move_to(CX+s*50, CY-90); cr.line_to(CX+s*104, CY-92); cr.line_to(CX+s*96, CY-50); cr.close_path(); ink(cr, ec)
        elif k=='poodle':
            for (dx,dy,r) in ((96,-20,30),(104,16,28),(98,50,26)):
                cr.arc(CX+s*dx, CY+dy, r, 0, 2*math.pi); ink(cr, ec)
    if m.get('earring'):
        cr.arc(CX+104, CY+64 if k=='floppy' else CY-36, 9, 0, 2*math.pi); cr.set_source_rgb(*GOLD); cr.set_line_width(5); cr.stroke()

def body_neck(cr, fur):
    rrect(cr, CX-36, CY+70, 72, 60, 18); ink(cr, darker(fur,0.85))

def face(cr, m):
    fur = hexc(m['fur'])
    body_neck(cr, fur)
    ears_back(cr, fur, hexc(m.get('inner','#F4A6B5')), m)
    head_path(cr, m); ink(cr, fur)
    cr.save(); head_path(cr, m); cr.clip()
    mk = m.get('marks'); mc = hexc(m.get('mark_col','#FFFFFF'))
    if mk=='husky':
        cr.move_to(CX, CY-60); cr.curve_to(CX-30, CY-40, CX-70, CY-20, CX-96, CY+10); cr.line_to(CX-96, CY+120); cr.line_to(CX+96, CY+120); cr.line_to(CX+96, CY+10)
        cr.curve_to(CX+70, CY-20, CX+30, CY-40, CX, CY-60); cr.close_path(); cr.set_source_rgb(*mc); cr.fill()
        for s in (-1,1): cr.arc(CX+s*40, CY-44, 9, 0, 2*math.pi); cr.fill()
    elif mk=='blaze':
        cr.move_to(CX-10, CY-110); cr.curve_to(CX-14, CY-40, CX-60, CY+10, CX-70, CY+120); cr.line_to(CX+70, CY+120)
        cr.curve_to(CX+60, CY+10, CX+14, CY-40, CX+10, CY-110); cr.close_path(); cr.set_source_rgb(*mc); cr.fill()
    elif mk=='spots':
        rnd = random.Random(m.get('seed',3))
        for _ in range(14):
            cr.arc(CX+rnd.uniform(-85,85), CY+rnd.uniform(-95,85), rnd.uniform(5,11), 0, 2*math.pi); cr.set_source_rgb(*mc); cr.fill()
    elif mk=='patch':
        cr.arc(CX+42, CY-12, 40, 0, 2*math.pi); cr.set_source_rgb(*mc); cr.fill()
    elif mk=='cheeks':   # shiba
        for s in (-1,1):
            cr.save(); cr.translate(CX+s*46, CY+48); cr.scale(1.2,1); cr.arc(0,0,44,0,2*math.pi); cr.restore(); cr.set_source_rgb(*mc); cr.fill()
        for s in (-1,1): cr.arc(CX+s*38, CY-42, 8, 0, 2*math.pi); cr.fill()
    elif mk=='points':   # doberman tan brows + muzzle
        for s in (-1,1): cr.arc(CX+s*38, CY-40, 10, 0, 2*math.pi); cr.set_source_rgb(*mc); cr.fill()
    elif mk=='tricolor':  # beagle
        cr.move_to(CX-90, CY-120); cr.line_to(CX+90, CY-120); cr.line_to(CX+90, CY-20); cr.curve_to(CX+40, CY-40, CX+20, CY-50, CX+12, CY-110)
        cr.line_to(CX-12, CY-110); cr.curve_to(CX-20, CY-50, CX-40, CY-40, CX-90, CY-20); cr.close_path(); cr.set_source_rgb(*hexc(m.get('mark_col2','#2B2B2B'))); cr.fill()
        cr.move_to(CX-10, CY-110); cr.curve_to(CX-14, CY-40, CX-60, CY+10, CX-70, CY+120); cr.line_to(CX+70, CY+120)
        cr.curve_to(CX+60, CY+10, CX+14, CY-40, CX+10, CY-110); cr.close_path(); cr.set_source_rgb(*mc); cr.fill()
    if m.get('wrinkles'):
        for k in range(2):
            cr.move_to(CX-30, CY-60+k*12); cr.curve_to(CX-10, CY-68+k*12, CX+10, CY-68+k*12, CX+30, CY-60+k*12)
            cr.set_source_rgb(*darker(fur,0.6)); cr.set_line_width(3.5); cr.stroke()
    cr.restore()
    head_path(cr, m); cr.set_source_rgb(*INK); cr.set_line_width(LW); cr.stroke()
    if m['ears']=='poodle':
        for (dx,dy,r) in ((-40,-96,30),(0,-108,34),(40,-96,30)):
            cr.arc(CX+dx, CY+dy, r, 0, 2*math.pi); ink(cr, fur)
    ears_front(cr, fur, m)
    # muzzle
    mzc = hexc(m.get('muzzle', '#FFFFFF')) if m.get('muzzle') else lighter(fur, 0.45)
    cr.save(); cr.translate(CX, CY+44); cr.scale(1.22, 0.86); cr.arc(0,0,44,0,2*math.pi); cr.restore(); ink(cr, mzc, 4.5)
    # nose
    cr.move_to(CX-20, CY+20); cr.curve_to(CX-20, CY+6, CX+20, CY+6, CX+20, CY+20); cr.curve_to(CX+18, CY+34, CX+4, CY+38, CX, CY+38)
    cr.curve_to(CX-4, CY+38, CX-18, CY+34, CX-20, CY+20); cr.close_path(); ink(cr, hexc(m.get('nose','#1E1E22')), 4)
    cr.arc(CX-7, CY+15, 4, 0, 2*math.pi); cr.set_source_rgba(1,1,1,0.6); cr.fill()
    line(cr, [(CX, CY+38), (CX, CY+50)], 4)
    return fur

def body(cr, m):
    c = hexc(m['top_col']); kind = m['top']
    cr.move_to(20, 345); cr.curve_to(30, 285, 90, 262, 160, 262); cr.curve_to(230, 262, 290, 285, 300, 345); cr.close_path()
    ink(cr, c)
    if kind=='hoodie':
        cr.move_to(CX-70, 266); cr.curve_to(CX-50, 304, CX+50, 304, CX+70, 266); ink(cr, darker(c))
        for s in (-1,1): line(cr, [(CX+s*20, 292), (CX+s*24, 330)], 4)
    elif kind=='turtleneck':
        rrect(cr, CX-46, 248, 92, 34, 14); ink(cr, darker(c,0.9))
        for k in range(-3,4): line(cr, [(CX+k*12, 252), (CX+k*12, 278)], 2.5, darker(c,0.6))
    elif kind=='leather':
        cr.move_to(CX-34, 264); cr.line_to(CX, 345); cr.line_to(CX+34, 264); cr.close_path(); ink(cr, hexc(m.get('shirt','#EDEDED')))
        for s in (-1,1):
            cr.move_to(CX+s*34, 264); cr.line_to(CX+s*8, 345); cr.line_to(CX+s*66, 312); cr.line_to(CX+s*76, 272); cr.close_path(); ink(cr, lighter(c,0.12))
        line(cr, [(CX+40, 300), (CX+28, 345)], 3, (0.75,0.75,0.8))
    elif kind=='tracksuit':
        line(cr, [(CX, 266), (CX, 345)], 4)
        for s in (-1,1):
            line(cr, [(CX+s*90, 284), (CX+s*130, 345)], 9, hexc(m.get('stripe','#FFFFFF')))
        cr.move_to(CX-40, 266); cr.curve_to(CX-20, 280, CX+20, 280, CX+40, 266); cr.set_source_rgb(*INK); cr.set_line_width(4); cr.stroke()
    elif kind=='tee':
        cr.move_to(CX-40, 266); cr.curve_to(CX-20, 290, CX+20, 290, CX+40, 266); cr.set_source_rgb(*INK); cr.set_line_width(4); cr.stroke()
        if m.get('print'):
            cr.arc(CX, 300, 12, 0, 2*math.pi); ink(cr, hexc(m['print']), 4)
    elif kind=='overalls':
        rrect(cr, CX-55, 300, 110, 60, 10); ink(cr, hexc(m.get('shirt','#3F6FB5')))
        for s in (-1,1):
            line(cr, [(CX+s*45, 300), (CX+s*70, 268)], 12, hexc(m.get('shirt','#3F6FB5'))); line(cr, [(CX+s*45, 300), (CX+s*70, 268)], 3)
            cr.arc(CX+s*44, 306, 5, 0, 2*math.pi); ink(cr, GOLD, 3)
    if m.get('chain'):
        for k in range(13):
            t=k/12; x = CX-50+100*t; y = 268+26*math.sin(t*math.pi)
            cr.save(); cr.translate(x,y); cr.rotate(t*2-1); cr.scale(1,0.6); cr.arc(0,0,6,0,2*math.pi); cr.restore()
            cr.set_source_rgb(*GOLD); cr.set_line_width(4); cr.stroke()

def eyes(cr, m, fur):
    kind = m['eyes']; iris = hexc(m.get('iris','#9BD45A')); ey = CY-8
    def eye(x, lid=0.5, look=0.25, slit=True):
        cr.save(); cr.translate(x, ey); cr.scale(1.25,1)
        cr.arc(0,0,20,0,2*math.pi); cr.restore()
        ink(cr, (1,1,0.97), 4.5)
        cr.save(); cr.translate(x, ey); cr.scale(1.25,1); cr.arc(0,0,20,0,2*math.pi); cr.restore(); cr.save(); cr.clip()
        cr.arc(x+look*12, ey+2, 15, 0, 2*math.pi); cr.set_source_rgb(*iris); cr.fill()
        if slit:
            cr.save(); cr.translate(x+look*12, ey+2); cr.scale(0.3,1); cr.arc(0,0,13,0,2*math.pi); cr.restore()
        else:
            cr.arc(x+look*12, ey+2, 7, 0, 2*math.pi)
        cr.set_source_rgb(*INK); cr.fill()
        # heavy lid
        if lid>0:
            cr.rectangle(x-30, ey-24, 60, 44*lid); cr.set_source_rgb(*darker(fur,0.9)); cr.fill()
        cr.restore()
        if lid>0:
            line(cr, [(x-25, ey-22+44*lid), (x+25, ey-22+44*lid)], 4.5)
    if kind=='bored':
        for s in (-1,1): eye(CX+s*40, 0.52)
    elif kind=='sleepy':
        for s in (-1,1): eye(CX+s*40, 0.68, 0)
    elif kind=='side':      # unimpressed side-eye
        for s in (-1,1): eye(CX+s*40, 0.45, 0.6)
    elif kind=='angry':
        for s in (-1,1):
            eye(CX+s*40, 0.3, 0.1)
            line(cr, [(CX+s*64, ey-30), (CX+s*18, ey-16)], 7)
    elif kind=='wide':
        for s in (-1,1): eye(CX+s*40, 0, 0.15, False)
    elif kind=='wink':
        eye(CX-40, 0.45)
        line(cr, [(CX+18, ey+2), (CX+40, ey-8), (CX+62, ey+2)], 5)

def mouth(cr, m):
    k = m['mouth']; my = CY+56
    if k=='flat':
        line(cr, [(CX-24, my+4), (CX, my-4), (CX+24, my+4)], 4.5)
    elif k=='pant':     # happy panting dog
        cr.move_to(CX-28, my-2); cr.curve_to(CX-18, my+20, CX+18, my+20, CX+28, my-2); cr.close_path(); ink(cr, (0.35,0.08,0.12), 4.5)
        cr.move_to(CX-12, my+8); cr.curve_to(CX-14, my+40, CX+14, my+40, CX+12, my+8); ink(cr, hexc('#FF6F86'), 4)
        line(cr, [(CX, my+14), (CX, my+30)], 2.5, (0.75,0.25,0.35))
    elif k=='smirk':
        line(cr, [(CX-16, my+10), (CX+6, my+12), (CX+22, my+2)], 4.5)
    elif k=='fang':
        line(cr, [(CX-22, my+6), (CX, my+12), (CX+22, my+6)], 4.5)
        cr.move_to(CX+6, my+11); cr.line_to(CX+11, my+24); cr.line_to(CX+16, my+9); cr.close_path(); ink(cr, (1,1,1), 3)
    elif k=='tongue':
        line(cr, [(CX-20, my+6), (CX, my+12), (CX+20, my+6)], 4.5)
        cr.move_to(CX-10, my+11); cr.curve_to(CX-12, my+34, CX+12, my+34, CX+10, my+11); ink(cr, hexc('#FF6F86'), 4)
    elif k=='gum':
        line(cr, [(CX-20, my+8), (CX-2, my+10)], 4.5)
        cr.arc(CX+14, my+14, 22, 0, 2*math.pi); ink(cr, hexc('#FF8CC6'), 4)
        cr.arc(CX+7, my+7, 5, 0, 2*math.pi); cr.set_source_rgba(1,1,1,0.8); cr.fill()
    elif k=='grin':
        cr.move_to(CX-26, my+2); cr.curve_to(CX-14, my+26, CX+14, my+26, CX+26, my+2); cr.close_path(); ink(cr, (0.35,0.08,0.12), 4.5)
        cr.save(); cr.move_to(CX-26, my+2); cr.curve_to(CX-14, my+26, CX+14, my+26, CX+26, my+2); cr.close_path(); cr.clip()
        cr.rectangle(CX-26, my, 52, 8); cr.set_source_rgb(*(GOLD if m.get('grill') else (1,1,1))); cr.fill(); cr.restore()
    elif k=='fish':   # fish bone in mouth
        line(cr, [(CX-14, my+10), (CX+4, my+10)], 4.5)
        line(cr, [(CX-4, my+10), (CX+60, my+2)], 4, (0.95,0.95,0.92))
        for t in range(4):
            x = CX+10+t*12; y = my+8-t*2
            line(cr, [(x, y-8), (x, y+8)], 3, (0.95,0.95,0.92))
        cr.move_to(CX+58, my+2); cr.line_to(CX+72, my-8); cr.line_to(CX+72, my+12); cr.close_path(); ink(cr, (0.95,0.95,0.92), 3)

def eyewear(cr, m):
    g = m.get('glasses'); ey = CY-8
    if g=='shades':
        cr.move_to(CX-78, ey-18); cr.line_to(CX+78, ey-18); cr.line_to(CX+70, ey+12); cr.curve_to(CX+50, ey+24, CX+16, ey+22, CX+8, ey+6)
        cr.line_to(CX-8, ey+6); cr.curve_to(CX-16, ey+22, CX-50, ey+24, CX-70, ey+12); cr.close_path(); ink(cr, (0.1,0.1,0.13))
        line(cr, [(CX-56, ey+8), (CX-40, ey-10)], 4, (0.6,0.6,0.7)); line(cr, [(CX+28, ey+8), (CX+44, ey-10)], 4, (0.6,0.6,0.7))
    elif g=='heart':
        for s in (-1,1):
            x = CX+s*40; cr.move_to(x, ey+18)
            cr.curve_to(x-34, ey-2, x-20, ey-28, x, ey-12); cr.curve_to(x+20, ey-28, x+34, ey-2, x, ey+18); ink(cr, hexc('#FF4F8B'))
        line(cr, [(CX-10, ey-6), (CX+10, ey-6)], 4)
    elif g=='3d':
        rrect(cr, CX-80, ey-20, 160, 36, 6); ink(cr, (0.97,0.97,0.97))
        rrect(cr, CX-70, ey-14, 56, 24, 4); cr.set_source_rgba(*hexc('#E53935'),0.85); cr.fill()
        rrect(cr, CX+14, ey-14, 56, 24, 4); cr.set_source_rgba(*hexc('#1E88E5'),0.85); cr.fill()
    elif g=='monocle':
        cr.arc(CX+40, ey, 27, 0, 2*math.pi); cr.set_source_rgb(*GOLD); cr.set_line_width(5); cr.stroke()
        line(cr, [(CX+64, ey+12), (CX+80, ey+70)], 2.5, GOLD)

def hat(cr, m):
    h = m.get('hat'); c = hexc(m.get('hat_col','#222222'))
    if h=='beanie':
        cr.move_to(CX-96, CY-60); cr.curve_to(CX-96, CY-150, CX+96, CY-150, CX+96, CY-60); cr.close_path(); ink(cr, c)
        rrect(cr, CX-100, CY-74, 200, 30, 12); ink(cr, darker(c,0.85))
        for k in range(-5,6): line(cr, [(CX+k*17, CY-72), (CX+k*17, CY-48)], 2.5, darker(c,0.6))
    elif h=='cap':
        cr.move_to(CX-92, CY-58); cr.curve_to(CX-92, CY-140, CX+92, CY-140, CX+92, CY-58); cr.close_path(); ink(cr, c)
        cr.move_to(CX-92, CY-58); cr.curve_to(CX-60, CY-38, CX+120, CY-40, CX+138, CY-58); cr.curve_to(CX+110, CY-70, CX-40, CY-70, CX-92, CY-58); ink(cr, darker(c,0.8))
        cr.arc(CX, CY-136, 7, 0, 2*math.pi); ink(cr, darker(c), 3)
    elif h=='bucket':
        cr.move_to(CX-74, CY-70); cr.curve_to(CX-70, CY-145, CX+70, CY-145, CX+74, CY-70); cr.close_path(); ink(cr, c)
        cr.save(); cr.translate(CX, CY-66); cr.scale(1,0.25); cr.arc(0,0,118,0,2*math.pi); cr.restore(); ink(cr, darker(c,0.9))
        cr.move_to(CX-74, CY-70); cr.curve_to(CX-70, CY-145, CX+70, CY-145, CX+74, CY-70); ink(cr, c)
        cr.rectangle(CX-74, CY-90, 148, 10); cr.set_source_rgb(*hexc(m.get('band','#111111'))); cr.fill()
    elif h=='headband':
        cr.move_to(CX-94, CY-56); cr.curve_to(CX-60, CY-86, CX+60, CY-86, CX+94, CY-56); cr.line_to(CX+92, CY-38); cr.curve_to(CX+60, CY-66, CX-60, CY-66, CX-92, CY-38); cr.close_path(); ink(cr, c)
        line(cr, [(CX+92, CY-48), (CX+126, CY-20)], 10, c); line(cr, [(CX+92, CY-48), (CX+120, CY-8)], 10, c)
    elif h=='beret':
        cr.save(); cr.translate(CX-14, CY-92); cr.rotate(-0.18); cr.scale(1.15,0.5); cr.arc(0,0,82,0,2*math.pi); cr.restore(); ink(cr, c)
        cr.arc(CX-24, CY-132, 6, 0, 2*math.pi); ink(cr, darker(c), 3)
    elif h=='headphones':
        cr.arc(CX, CY-20, 110, math.pi*1.06, math.pi*1.94); cr.set_source_rgb(*INK); cr.set_line_width(18); cr.stroke()
        cr.arc(CX, CY-20, 110, math.pi*1.06, math.pi*1.94); cr.set_source_rgb(*c); cr.set_line_width(9); cr.stroke()
        for s in (-1,1):
            rrect(cr, CX+s*108-20, CY-40, 40, 66, 16); ink(cr, c)
            rrect(cr, CX+s*108-10, CY-28, 20, 42, 8); cr.set_source_rgb(*hexc(m.get('hp_acc','#FF4081'))); cr.fill()

def dog(path, m):
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, S, S); cr = cairo.Context(surf)
    cr.rectangle(0,0,S,S); cr.set_source_rgb(*hexc(m['bg'])); cr.fill()
    body(cr, m)
    fur = face(cr, m)
    eyes(cr, m, fur)
    eyewear(cr, m)
    mouth(cr, m)
    hat(cr, m)
    surf.write_to_png(path)

C = [
 dict(seed=1, bg='#A7D8C9', fur='#E3913F', ears='pointy', inner='#F7C9A8', marks='cheeks', mark_col='#FFF4E6', eyes='bored', iris='#5D3A1A', mouth='flat', muzzle='#FFF4E6', top='hoodie', top_col='#2B2D42', hat='beanie', hat_col='#2A9D8F', chain=1),
 dict(seed=2, bg='#8ECAE6', fur='#5F6B78', ears='pointy', inner='#E8D7D0', marks='husky', mark_col='#F5F7FA', eyes='side', iris='#64B5F6', mouth='smirk', muzzle='#F5F7FA', top='leather', top_col='#1B1B1E', earring=1, glasses=None, hat='cap', hat_col='#E63946'),
 dict(seed=3, bg='#F4D35E', fur='#D8B48A', ears='fold', ear_col='#2B2522', marks=None, muzzle='#2B2522', nose='#111111', wrinkles=1, eyes='wide', iris='#4E342E', mouth='tongue', top='tracksuit', top_col='#E76F51', stripe='#FFFFFF', glasses='shades'),
 dict(seed=4, bg='#FFC8DD', fur='#FFFFFF', ears='floppy', ear_col='#2B2B2B', marks='spots', mark_col='#2B2B2B', eyes='wink', iris='#4E342E', mouth='pant', top='tee', top_col='#FF4F8B', print='#FFFFFF', glasses='heart'),
 dict(seed=5, bg='#E9C46A', fur='#2A2A2E', ears='pointy', inner='#7A5C52', marks='points', mark_col='#B86B2E', muzzle='#B86B2E', eyes='angry', iris='#8D5524', mouth='fang', top='leather', top_col='#2A2A2A', shirt='#E63946', chain=1, glasses='shades'),
 dict(seed=6, bg='#CDB4DB', fur='#C8823C', ears='floppy', ear_col='#8B4F1E', marks='tricolor', mark_col='#FFFFFF', mark_col2='#2B2B2B', eyes='sleepy', iris='#4E342E', mouth='flat', top='overalls', top_col='#FFD166', shirt='#3A6EA5', hat='bucket', hat_col='#2A9D8F', band='#E9C46A'),
 dict(seed=7, bg='#B7E4C7', fur='#E7A85C', ears='big', inner='#F7CFA8', marks='blaze', mark_col='#FFFFFF', eyes='bored', iris='#5D3A1A', mouth='gum', top='turtleneck', top_col='#264653', hat='headphones', hat_col='#F8F9FA', hp_acc='#E76F51'),
 dict(seed=8, bg='#FFB4A2', fur='#F2F2F2', ears='poodle', marks=None, eyes='side', iris='#3E2723', mouth='smirk', muzzle='#FFFFFF', top='turtleneck', top_col='#8E7CC3', glasses='monocle', earring=1),
 dict(seed=9, bg='#90E0EF', fur='#E8B96A', ears='floppy', ear_col='#D49A45', eyes='wide', iris='#4E342E', mouth='pant', top='hoodie', top_col='#F4A261', hat='cap', hat_col='#1D3557'),
 dict(seed=10, bg='#FDE2E4', fur='#2B2B2B', ears='floppy', ear_col='#1C1C1C', marks='blaze', mark_col='#FFFFFF', eyes='angry', iris='#795548', mouth='grin', grill=1, top='tracksuit', top_col='#7B2CBF', stripe='#FFD60A', hat='headband', hat_col='#06D6A0', chain=1),
 dict(seed=11, bg='#ADE8F4', fur='#E6D3B3', ears='fold', ear_col='#C9A97A', w=1.08, wrinkles=1, muzzle='#F5EBDD', eyes='sleepy', iris='#4E342E', mouth='fang', top='overalls', top_col='#F28482', shirt='#355070', glasses='3d', hat='beret', hat_col='#C1121F'),
 dict(seed=12, bg='#C3B1E1', fur='#8B5A2B', ears='floppy', ear_col='#6B4220', marks='patch', mark_col='#F5F0E6', eyes='bored', iris='#3E2723', mouth='fish', top='tee', top_col='#06D6A0', print='#FFFFFF', hat='beanie', hat_col='#F72585'),
]
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
for i, m in enumerate(C, 1): dog(os.path.join(out, f"avatar_dog_{i:02d}.png"), m)
sheet = cairo.ImageSurface(cairo.FORMAT_ARGB32, 6*S+70, 2*S+30); c = cairo.Context(sheet)
c.set_source_rgb(0.05,0.05,0.07); c.paint()
for i in range(len(C)):
    img = cairo.ImageSurface.create_from_png(os.path.join(out, f"avatar_dog_{i+1:02d}.png"))
    x = 10+(i%6)*(S+10); y = 10+(i//6)*(S+10)
    c.save(); rrect(c,x,y,S,S,40); c.clip(); c.set_source_surface(img,x,y); c.paint(); c.restore()
sheet.write_to_png(os.path.join(os.path.dirname(out), "dogs.png"))

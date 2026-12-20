import cairocffi as cairo, math, sys, os
S = 320
def hexc(h): h=h.lstrip('#'); return tuple(int(h[i:i+2],16)/255 for i in (0,2,4))
def darker(c,f=0.75): return tuple(x*f for x in c)
def lighter(c,f=0.35): return tuple(x+(1-x)*f for x in c)

def rrect(cr,x,y,w,h,r):
    cr.new_sub_path()
    cr.arc(x+w-r,y+r,r,-math.pi/2,0); cr.arc(x+w-r,y+h-r,r,0,math.pi/2)
    cr.arc(x+r,y+h-r,r,math.pi/2,math.pi); cr.arc(x+r,y+r,r,math.pi,1.5*math.pi); cr.close_path()

def body_path(cr, shape, cx):
    if shape=='round':
        cr.arc(cx, 235, 125, 0, 2*math.pi)
    elif shape=='tall':
        rrect(cr, cx-105, 70, 210, 300, 90)
    elif shape=='square':
        rrect(cr, cx-120, 95, 240, 280, 46)
    elif shape=='ghost':
        cr.move_to(cx-115, 360); cr.line_to(cx-115, 190)
        cr.curve_to(cx-115, 60, cx+115, 60, cx+115, 190); cr.line_to(cx+115, 360); cr.close_path()
    elif shape=='blob':
        cr.move_to(cx-140, 360)
        cr.curve_to(cx-150, 200, cx-90, 95, cx, 95)
        cr.curve_to(cx+90, 95, cx+150, 200, cx+140, 360); cr.close_path()
    elif shape=='pear':
        cr.move_to(cx-135, 360)
        cr.curve_to(cx-140, 250, cx-60, 230, cx-60, 150)
        cr.curve_to(cx-60, 80, cx+60, 80, cx+60, 150)
        cr.curve_to(cx+60, 230, cx+140, 250, cx+135, 360); cr.close_path()

def eye(cr, x, y, r, look=(0.25,0.15), lid=None):
    cr.arc(x,y,r,0,2*math.pi); cr.set_source_rgb(1,1,1); cr.fill_preserve()
    cr.set_source_rgba(0,0,0,0.25); cr.set_line_width(3); cr.stroke()
    pr = r*0.52
    cr.arc(x+look[0]*r, y+look[1]*r, pr, 0, 2*math.pi); cr.set_source_rgb(0.08,0.08,0.12); cr.fill()
    cr.arc(x+look[0]*r-pr*0.35, y+look[1]*r-pr*0.4, pr*0.3, 0, 2*math.pi); cr.set_source_rgb(1,1,1); cr.fill()
    if lid:
        cr.save(); cr.arc(x,y,r+1,0,2*math.pi); cr.clip()
        cr.rectangle(x-r-2,y-r-2,2*r+4,r*lid*2); cr.set_source_rgb(*lid_col); cr.fill(); cr.restore()

def monster(path, m):
    global lid_col
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, S, S); cr = cairo.Context(surf)
    cr.set_antialias(cairo.ANTIALIAS_BEST)
    g = cairo.LinearGradient(0,0,S,S); g.add_color_stop_rgb(0,*hexc(m['bg'][0])); g.add_color_stop_rgb(1,*hexc(m['bg'][1]))
    cr.rectangle(0,0,S,S); cr.set_source(g); cr.fill()
    # soft light
    rg = cairo.RadialGradient(70,60,0,70,60,220); rg.add_color_stop_rgba(0,1,1,1,0.25); rg.add_color_stop_rgba(1,1,1,1,0)
    cr.rectangle(0,0,S,S); cr.set_source(rg); cr.fill()
    col = hexc(m['body']); lid_col = darker(col,0.85); cx = 160
    # horns / ears / antennae behind body
    ex = m.get('extra')
    if ex=='horns':
        for s in (-1,1):
            cr.move_to(cx+s*60, 140); cr.curve_to(cx+s*80, 80, cx+s*110, 60, cx+s*120, 40)
            cr.curve_to(cx+s*115, 85, cx+s*100, 120, cx+s*95, 150); cr.close_path()
            cr.set_source_rgb(*hexc('#FFF1D6')); cr.fill()
    if ex=='antennae':
        for s in (-1,1):
            cr.move_to(cx+s*35, 120); cr.curve_to(cx+s*40, 70, cx+s*80, 60, cx+s*85, 40)
            cr.set_source_rgb(*darker(col,0.7)); cr.set_line_width(9); cr.set_line_cap(cairo.LINE_CAP_ROUND); cr.stroke()
            cr.arc(cx+s*85, 40, 16, 0, 2*math.pi); cr.set_source_rgb(*hexc(m.get('accent','#FFE066'))); cr.fill()
    if ex=='ears':
        for s in (-1,1):
            cr.arc(cx+s*95, 120, 42, 0, 2*math.pi); cr.set_source_rgb(*darker(col,0.85)); cr.fill()
            cr.arc(cx+s*95, 120, 24, 0, 2*math.pi); cr.set_source_rgb(*lighter(col,0.45)); cr.fill()
    # body
    body_path(cr, m['shape'], cx)
    bg = cairo.LinearGradient(0,80,0,360); bg.add_color_stop_rgb(0,*lighter(col,0.12)); bg.add_color_stop_rgb(1,*darker(col,0.82))
    cr.set_source(bg); cr.fill_preserve(); cr.set_source_rgba(0,0,0,0.18); cr.set_line_width(4); cr.stroke()
    # belly / spots
    if m.get('spots'):
        cr.save(); body_path(cr, m['shape'], cx); cr.clip()
        for (x,y,r) in [(cx-80,300,22),(cx+90,270,16),(cx+60,330,26),(cx-95,220,12),(cx+105,200,10)]:
            cr.arc(x,y,r,0,2*math.pi); cr.set_source_rgba(*darker(col,0.7),0.6); cr.fill()
        cr.restore()
    if m.get('belly'):
        cr.save(); body_path(cr, m['shape'], cx); cr.clip()
        cr.arc(cx, 360, 85, 0, 2*math.pi); cr.set_source_rgb(*lighter(col,0.4)); cr.fill(); cr.restore()
    if ex=='tuft':
        for dx,h in ((-18,40),(0,55),(18,40)):
            cr.move_to(cx+dx-12, 100); cr.line_to(cx+dx, 100-h); cr.line_to(cx+dx+12,100); cr.close_path()
            cr.set_source_rgb(*darker(col,0.8)); cr.fill()
    # eyes
    ey = m.get('eye_y', 170)
    n = m['eyes']
    if n==1: eye(cr, cx, ey, 46, m.get('look',(0.2,0.1)), m.get('lid'))
    elif n==2:
        for s in (-1,1): eye(cr, cx+s*44, ey, 30, m.get('look',(0.25,0.1)), m.get('lid'))
    elif n==3:
        eye(cr, cx, ey-22, 24, m.get('look',(0,0.2)), m.get('lid'))
        for s in (-1,1): eye(cr, cx+s*52, ey+8, 22, m.get('look',(0.2,0.1)), m.get('lid'))
    # mouth
    my = m.get('mouth_y', 248); mo = m['mouth']
    cr.set_line_cap(cairo.LINE_CAP_ROUND)
    if mo=='smile':
        cr.arc(cx, my-30, 45, 0.2*math.pi, 0.8*math.pi); cr.set_source_rgb(0.12,0.06,0.1); cr.set_line_width(9); cr.stroke()
    elif mo=='grin':
        cr.move_to(cx-60, my-8); cr.curve_to(cx-40, my+45, cx+40, my+45, cx+60, my-8); cr.close_path()
        cr.set_source_rgb(0.25,0.05,0.12); cr.fill_preserve()
        cr.save(); cr.clip()
        cr.arc(cx, my+45, 30, 0, 2*math.pi); cr.set_source_rgb(*hexc('#FF6F91')); cr.fill()
        cr.restore()
    elif mo=='fangs':
        cr.move_to(cx-55, my); cr.curve_to(cx-30, my+30, cx+30, my+30, cx+55, my)
        cr.set_source_rgb(0.12,0.06,0.1); cr.set_line_width(8); cr.stroke()
        for s in (-1,1):
            x = cx+s*28; cr.move_to(x-10, my+18); cr.line_to(x, my+44); cr.line_to(x+10, my+18); cr.close_path()
            cr.set_source_rgb(1,1,1); cr.fill()
    elif mo=='o':
        cr.save(); cr.translate(cx, my+10); cr.scale(1,1.25); cr.arc(0,0,18,0,2*math.pi); cr.restore()
        cr.set_source_rgb(0.25,0.05,0.12); cr.fill()
    elif mo=='teeth':
        rrect(cr, cx-62, my-6, 124, 46, 20); cr.set_source_rgb(0.25,0.05,0.12); cr.fill()
        for i in range(5):
            x = cx-56+i*24; cr.move_to(x, my-2); cr.line_to(x+12, my+16); cr.line_to(x+24, my-2); cr.close_path()
            cr.set_source_rgb(1,1,1); cr.fill()
    elif mo=='tongue':
        cr.arc(cx, my-25, 40, 0.15*math.pi, 0.85*math.pi); cr.set_source_rgb(0.12,0.06,0.1); cr.set_line_width(8); cr.stroke()
        cr.arc(cx+14, my+18, 14, 0, math.pi); cr.set_source_rgb(*hexc('#FF6F91')); cr.fill()
    # cheeks
    if m.get('cheeks'):
        for s in (-1,1):
            cr.arc(cx+s*82, my-12, 16, 0, 2*math.pi); cr.set_source_rgba(1,0.45,0.55,0.45); cr.fill()
    surf.write_to_png(path)

M = [
 dict(bg=('#FF9A8B','#FF6A88'), body='#7C5CFF', shape='blob',   eyes=2, mouth='grin',  extra='horns', cheeks=1),
 dict(bg=('#43E97B','#38F9D7'), body='#FF8A3D', shape='round',  eyes=1, mouth='fangs', extra='tuft', spots=1),
 dict(bg=('#4FACFE','#00F2FE'), body='#2EC4B6', shape='tall',   eyes=3, mouth='teeth', extra='antennae', accent='#FF4D8D'),
 dict(bg=('#FDDB92','#F6A35C'), body='#E63973', shape='ghost',  eyes=2, mouth='o',     extra='ears', belly=1),
 dict(bg=('#A18CD1','#FBC2EB'), body='#3DDC84', shape='square', eyes=2, mouth='tongue',extra='antennae', accent='#FFE066', cheeks=1),
 dict(bg=('#30CFD0','#330867'), body='#FFC93C', shape='pear',   eyes=1, mouth='smile', extra='horns', look=(-0.2,0.15)),
 dict(bg=('#F093FB','#F5576C'), body='#1FA2FF', shape='round',  eyes=3, mouth='grin',  extra='tuft', lid=0.35),
 dict(bg=('#5EE7DF','#B490CA'), body='#FF5E62', shape='blob',   eyes=2, mouth='teeth', extra='ears', spots=1, lid=0.3),
 dict(bg=('#FCCB90','#D57EEB'), body='#00B894', shape='tall',   eyes=1, mouth='tongue',extra='horns', belly=1),
 dict(bg=('#13547A','#80D0C7'), body='#FF7EB3', shape='square', eyes=3, mouth='o',     extra='antennae', accent='#7CFFCB'),
 dict(bg=('#F6D365','#FDA085'), body='#6C5CE7', shape='ghost',  eyes=2, mouth='fangs', extra='tuft', cheeks=1),
 dict(bg=('#84FAB0','#8FD3F4'), body='#2D3436', shape='pear',   eyes=2, mouth='smile', extra='ears', look=(0.1,0.3), cheeks=1),
]
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
for i, m in enumerate(M, 1):
    monster(os.path.join(out, f"avatar_monster_{i:02d}.png"), m)
# contact sheet
sheet = cairo.ImageSurface(cairo.FORMAT_ARGB32, 6*S+70, 2*S+30); c = cairo.Context(sheet)
c.set_source_rgb(0.05,0.05,0.07); c.paint()
for i in range(len(M)):
    img = cairo.ImageSurface.create_from_png(os.path.join(out, f"avatar_monster_{i+1:02d}.png"))
    x = 10+(i%6)*(S+10); y = 10+(i//6)*(S+10)
    c.save(); rrect(c,x,y,S,S,40); c.clip(); c.set_source_surface(img,x,y); c.paint(); c.restore()
sheet.write_to_png("/home/claude/avatars/sheet.png")

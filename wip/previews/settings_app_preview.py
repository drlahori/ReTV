from PIL import Image, ImageDraw, ImageFont
W,H=720,405
im=Image.new('RGB',(W,H),(14,15,20)); d=ImageDraw.Draw(im)
B='/usr/share/fonts/opentype/inter/Inter-Bold.otf'; R='/usr/share/fonts/opentype/inter/Inter-Medium.otf'
f=lambda p,s: ImageFont.truetype(p,s)
d.text((28,20),"ReTV Settings",font=f(B,20),fill=(240,240,245))
d.text((W-150,24),"192.168.1.11  •  03:07",font=f(R,11),fill=(140,140,155))
secs=[("Network","#3b82f6"),("Picture & Sound","#f59e0b"),("Display","#a855f7"),("Sound","#ec4899"),("Apps","#22c55e"),("Storage & RAM","#14b8a6"),("System","#64748b"),("Developer","#ef4444"),("About","#0ea5e9")]
y=62; sel=4
for i,(n,c) in enumerate(secs):
    if i==sel: d.rounded_rectangle((20,y-4,232,y+26),8,fill=(36,38,48),outline=c,width=2)
    d.ellipse((30,y+3,46,y+19),fill=c)
    d.text((56,y+2),n,font=f(B if i==sel else R,14),fill=(245,245,250) if i==sel else (170,170,185))
    y+=34
d.line((248,60,248,H-20),fill=(40,42,52),width=1)
d.text((268,62),"Apps",font=f(B,18),fill=(245,245,250))
d.text((268,86),"14 installed  •  RAM free 118 MB",font=f(R,11),fill=(140,140,155))
apps=[("YouTube","64 MB"),("Aurora Store","22 MB"),("TCL Browser","48 MB"),("File Manager","9 MB"),("F-Droid","12 MB")]
y=112
for i,(n,s) in enumerate(apps):
    bg=(30,32,42) if i else (44,46,58)
    d.rounded_rectangle((264,y,W-24,y+38),8,fill=bg)
    d.rounded_rectangle((274,y+7,298,y+31),6,fill=(70,72,90))
    d.text((310,y+11),n,font=f(B,13),fill=(240,240,245)); d.text((W-110,y+12),s,font=f(R,11),fill=(150,150,165))
    y+=44
bx=264
for t in ["Open","Force stop","Clear data","Uninstall"]:
    w=d.textlength(t,font=f(B,11))+24
    d.rounded_rectangle((bx,y+6,bx+w,y+30),12,fill=(34,197,94) if t=="Open" else (40,42,54))
    d.text((bx+12,y+11),t,font=f(B,11),fill=(10,20,12) if t=="Open" else (210,210,220)); bx+=w+8
im.save('/home/claude/retv/wip/previews/settings_app_preview.jpg',quality=80)

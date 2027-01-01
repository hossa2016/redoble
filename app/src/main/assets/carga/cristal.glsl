// Una cápsula de vidrio que se llena: olas, burbujas y luz que se cuela por el borde
void main(){
  vec2 p=pos();vec2 c=p-vec2(0.,.02);vec2 H=vec2(.215,.47);float d=box(c,H,.215);
  vec3 dk=acc*.10+vec3(.008,.010,.018);
  float n=fbm(p*2.2+vec2(0.,t*.05));
  vec3 col=dk*(.35+.8*n)+acc*.10*exp(-3.5*length(p-vec2(.35*sin(t*.13),-.55)))+turn(acc,.8)*.07*exp(-4.*length(p-vec2(-.35,.75)));
  float lit=.25+.75*lv;
  col+=acc*(.34*exp(-max(d,0.)*9.)+.10*exp(-max(d,0.)*2.8))*lit*(1.+.12*on*sin(t*1.9));
  col+=acc*.16*exp(-pow((p.y+.60)/.035,2.)-pow(p.x/.26,2.))*lit;                       // reflejo en la base
  if(d<0.){
    float rim=smoothstep(-.055,0.,d);vec2 nr=normalize(c-vec2(0.,clamp(c.y,-H.y+.215,H.y-.215))+1e-4);
    vec2 q=c*(1.-.05*rim);                                                                // el vidrio dobla lo de adentro
    float top=mix(-H.y+.03,H.y-.012,lv);float amp=.010+.007*on;
    float s1=top+amp*sin(q.x*13.+t*2.3)+amp*.6*sin(q.x*23.-t*3.1);
    float s2=top+.008+amp*sin(q.x*11.-t*1.7+1.)+amp*.5*sin(q.x*19.+t*2.6);
    vec3 in0=mix(dk*.8,acc*.13,smoothstep(.5,-.5,c.y))+.018;
    vec3 back=mix(acc*.35,hot(acc,.22)*.62,smoothstep(top-.35,top,q.y));
    float w2=smoothstep(.004,-.004,q.y-s2),w1=smoothstep(.003,-.003,q.y-s1);
    in0=mix(in0,back,w2);
    float ca=fbm(q*vec2(9.,6.)+vec2(t*.25,-t*.35*(.3+on)));float veins=pow(1.-abs(2.*fbm(q*vec2(7.,5.)+ca+vec2(0.,-t*.2))-1.),6.);
    float dep=clamp((s1-q.y)/.9,0.,1.);
    vec3 liq=mix(hot(acc,.16)*.95,turn(acc,-.35)*.34,pow(dep,.7));liq*=.82+.36*ca;liq+=hot(acc,.35)*veins*.34*(1.-dep);
    in0=mix(in0,liq,w1);
    in0+=hot(acc,.75)*exp(-pow((q.y-s1)/.0055,2.))*.75+hot(acc,.5)*exp(-abs(q.y-s1)*26.)*.20;   // la superficie brilla
    for(int i=0;i<14;i++){float f=float(i);float sp=(.05+.07*h1(f+3.))*(.25+on);float ph=fract(t*sp+h1(f));float r=(.005+.013*h1(f+7.))*(.6+.5*ph);
      vec2 b=vec2((h1(f+1.)-.5)*.27+.012*sin(t*1.4+f*2.),mix(-H.y+.075,top-.01,ph));vec2 e=q-b;float l=length(e);
      float fade=smoothstep(0.,.08,ph)*smoothstep(1.,.95,ph);
      in0+=fade*(hot(acc,.7)*.55*smoothstep(r*.45,r,l)*smoothstep(r*1.10,r*.96,l)+vec3(.8)*smoothstep(r*.32,0.,length(e-vec2(-r*.35,r*.38))));}
    // vidrio: borde, luz y reflejos
    in0+=rim*rim*(acc*.28+.05)*(.4+.6*smoothstep(-.6,.9,nr.y))+vec3(.9)*smoothstep(-.0065,-.001,d)*(.18+.5*pow(max(dot(nr,normalize(vec2(-.6,.8))),0.),3.)+.35*pow(max(dot(nr,normalize(vec2(.7,-.7))),0.),4.));
    float ex=c.x+.145+.018*sin(c.y*2.);in0+=vec3(1.)*.20*exp(-pow(ex/.016,2.))*smoothstep(-.40,-.05,c.y)*smoothstep(.37,.22,c.y);
    in0+=vec3(1.)*.10*exp(-pow((c.x-.165)/.007,2.))*smoothstep(-.30,-.1,c.y)*smoothstep(.20,.0,c.y);
    vec2 g=(c-vec2(-.055,.385))*mat2(.9,.43,-.43,.9);in0+=vec3(1.)*.42*exp(-pow(g.x/.07,2.)-pow(g.y/.018,2.));
    col=mix(col,in0,smoothstep(0.,-.0025,d));
  }
  gl_FragColor=fin(col);
}

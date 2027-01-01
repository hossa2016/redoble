// Gotas que suben, se estiran y se funden; el nivel del fondo es la batería
float campo(vec2 p){
  float top=mix(-1.02,.98,lv);float s=3.4*smoothstep(.17,-.20,p.y-top+.022*sin(p.x*7.+t*.8)+.014*sin(p.x*12.-t*1.1));
  s+=2.4*smoothstep(1.00,1.30,p.y+.03*sin(p.x*6.-t*.5));
  for(int i=0;i<8;i++){float f=float(i);float sp=(.030+.035*h1(f+4.))*(.45+.8*on);float ph=fract(t*sp+h1(f*1.7+.3));
    float r=(.050+.060*h1(f+11.))*(1.-.25*ph);vec2 q=vec2((h1(f+2.)-.5)*.74+.07*sin(t*.35+f*1.9),mix(top-.18,1.22,ph*ph*(1.6-.6*ph)));
    vec2 e=p-q;e.y*=.80+.25*sin(t*.7+f);r*=1.25;s+=1.15*r*r/(dot(e,e)+r*r*.42)*smoothstep(3.6*r,1.2*r,length(e));}
  return s;
}
void main(){
  vec2 p=pos();float s=campo(p);vec2 e=vec2(.004,0.);vec2 g=vec2(campo(p+e.xy)-s,campo(p+e.yx)-s)/.004;
  vec3 A=acc,B=mix(par(),acc,.25),C=turn(acc,acc.r>acc.b&&acc.g>acc.b?.35:-.45);
  float v=fbm(p*1.8+vec2(0.,-t*.05));
  vec3 bg=mix(vec3(.010,.008,.018)+B*.10,C*.055+.006,smoothstep(-1.,1.,p.y))*(.6+.8*v);
  float top=mix(-1.02,.98,lv);bg+=A*.26*exp(-max(p.y-top,0.)*3.2);
  float m=smoothstep(.97,1.03,s);
  float in1=clamp((s-1.)/1.6,0.,1.);vec3 n=normalize(vec3(-g*.13/((1.+.75*s)*(1.+.75*s)),1.));
  float dep=clamp((top-p.y)/1.3,0.,1.);
  vec3 k=mix(mix(A,C,.35),B*.62,dep*.9);k=mix(k*.55,k,in1)*(.62+.80*fbm(p*3.1+vec2(.15*sin(t*.2),-t*.11)));
  k+=hot(A,.5)*.50*pow(1.-n.z,1.3);                                                       // borde encendido
  float dif=max(dot(n,normalize(vec3(-.45,.75,.5))),0.);k*=.62+.62*dif;k+=vec3(1.)*.50*pow(max(dot(n,normalize(vec3(-.35,.65,.68))),0.),38.);
  k+=C*.25*max(-n.y,0.);
  vec3 bub=vec3(0.);
  for(int i=0;i<6;i++){float f=float(i);float ph=fract(t*(.012+.014*h1(f+21.))*(.45+.8*on)+h1(f+17.));float r=.05+.10*h1(f+23.);   // burbujas dentro de la masa
    vec2 b=vec2((h1(f+19.)-.5)*.85+.05*sin(t*.3+f*2.3),mix(-1.25,top-r*.9,ph));vec2 d=p-b;d.y*=.86+.18*sin(t*.5+f*1.3);float l=length(d)/r;
    float in2=smoothstep(1.,.88,l)*smoothstep(0.,.10,ph)*smoothstep(1.,.88,ph);vec2 u=d/r;
    bub=max(bub,in2*(hot(mix(A,C,.5),.12)*(.05+.30*max(dot(u,vec2(-.5,.8)),0.))+hot(A,.35)*.17*pow(min(l,1.),5.)));}
  k+=bub;
  vec3 col=bg+A*.22*smoothstep(.25,1.,s)*(1.-m)*s;col=mix(col,k,m);
  col*=1.-.38*exp(-pow(length((p-vec2(0.,.05))*vec2(1.,1.5))/.24,2.));                     // detrás del número, un poco más oscuro
  gl_FragColor=fin(col);
}

// Rayos que suben desde el conector hasta un núcleo que guarda la carga
float bolt(vec2 p,float k,float y0,float y1){
  float u=clamp((p.y-y0)/(y1-y0),0.,1.);float e=sin(u*3.14159);float tt=floor(t*11.+k*3.7);float mv=fract(t*11.+k*3.7);
  float a=mix(fbm(vec2(p.y*5.+k*9.,tt*1.7)),fbm(vec2(p.y*5.+k*9.,(tt+1.)*1.7)),mv)-.47;
  float b=ns(vec2(p.y*34.+k*5.,tt*2.3))-.5;
  float x=(a*.62+b*.045)*pow(e,.7)+(k-2.)*.018*e;
  float w=step(y0,p.y)*step(p.y,y1);float hz=smoothstep(y0-.10,y0+.12,p.y)*smoothstep(y1+.10,y1-.16,p.y);float l=abs(p.x-x);
  return (w*.0022/(l+.0011)*smoothstep(.16,.02,l)+hz*.010/(l+.05)*smoothstep(.5,.0,l))*(.35+.65*h1(tt+k*13.));
}
void main(){
  vec2 p=pos();vec2 C=vec2(0.,.14);vec2 c=p-C;float r=length(c),R=.205;float a=atan(c.x,c.y);
  vec3 cb=turn(acc,-.55);
  float sm=fbm(p*vec2(3.,1.6)+vec2(t*.04,-t*.10*(.3+on)));
  vec3 col=vec3(.006,.008,.016)+acc*.16*sm*sm*smoothstep(1.1,-.9,p.y)+cb*.05*sm*smoothstep(-.6,1.,p.y);
  col+=acc*.42*exp(-max(r-R,0.)*6.5)*(.3+.7*lv)*(1.+.14*on*sin(t*3.1));
  // conector
  float con=box(p-vec2(0.,-1.06),vec2(.075,.055),.03);col+=acc*.9*exp(-max(con,0.)*18.)*(.25+.75*on);
  if(on>.01){float s=0.;for(int i=0;i<5;i++)s+=bolt(p,float(i),-1.02,C.y-R+.02);
    col+=(acc*1.1+hot(acc,.5)*.25)*s*.42*on+vec3(1.)*pow(clamp(s*.11,0.,1.),2.2)*on;}
  // chispas que suben
  for(int i=0;i<16;i++){float f=float(i);float ph=fract(t*(.10+.14*h1(f))*(.3+on)+h1(f+5.));float x=(h1(f+2.)-.5)*.75*(1.-.65*ph)+.03*sin(t*1.5+f);
    vec2 q=vec2(x,mix(-1.05,C.y-.1,ph));float l=length(p-q);col+=hot(acc,.45)*.00055/(l*l+.00009)*.14*smoothstep(0.,.1,ph)*smoothstep(1.,.8,ph);}
  // núcleo
  if(r<R+.01){float z=sqrt(max(R*R-r*r,0.))/R;vec2 q=c/(R*(.55+.45*z));float an=t*.25;q=mat2(cos(an),-sin(an),sin(an),cos(an))*q;
    float f1=fbm(q*2.1+t*.22);float f2=fbm(q*3.2+f1*2.6-t*.3);float v=pow(1.-abs(2.*f2-1.),5.);
    vec3 k=mix(acc*.07,acc*.65,f1*f2*2.4*(.35+.65*lv))+hot(acc,.45)*v*(.20+.75*lv);k*=.35+.65*z;
    k*=mix(1.,.40,exp(-pow(r/.125,4.)));                                                   // centro más oscuro: ahí va el número
    k+=acc*.9*pow(1.-z,3.);k+=vec3(1.)*.35*exp(-pow(length(c-vec2(-.08,.115))/.035,2.));
    col=mix(col,k,smoothstep(R,R-.004,r));}
  // anillo de nivel
  float u=a/6.28318;u=u<0.?u+1.:u;float ring=abs(r-.262);float ticks=smoothstep(.18,.30,abs(fract(u*60.)-.5)*1.);float body=smoothstep(.013,.010,ring)*ticks;
  float full=smoothstep(lv+.002,lv-.002,u);col+=body*(vec3(.05)+acc*.06)+body*full*(hot(acc,.28)*1.05)+full*acc*.10*exp(-ring*38.);
  float hd=abs(u-lv);col+=body*vec3(1.)*exp(-hd*130.)*.9;
  col+=acc*.20*on*exp(-pow((r-.262-.5*fract(t*.45))/.012,2.))*(1.-fract(t*.45));          // onda
  gl_FragColor=fin(col);
}

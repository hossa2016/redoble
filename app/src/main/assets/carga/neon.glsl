// Un tubo de neón que se va encendiendo hasta cerrar el círculo, con su reflejo en el piso
vec3 tubo(vec2 c){
  float R=.315;float r=length(c);float u=atan(c.x,c.y)/6.28318;u=u<0.?u+1.:u;float d=abs(r-R);
  vec3 A=acc,B=par();vec3 k=mix(A,B,smoothstep(-1.,1.,-c.y/R));
  float W=.017;float full=lv>.995?1.:smoothstep(lv+.0035,lv-.0035,u)*smoothstep(-.002,.002,u);
  // puntas redondas
  vec2 e=R*vec2(sin(lv*6.28318),cos(lv*6.28318));full=max(full,step(.0001,lv)*smoothstep(W,W-.003,length(c-vec2(0.,R))));full=max(full,smoothstep(W,W-.003,length(c-e)));float tip=min(length(c-e),length(c-vec2(0.,R)));
  float td=mix(tip,d,smoothstep(lv+.02,lv-.02,u)*smoothstep(0.,.03,u));td=lv>.995?d:td;
  vec3 o=vec3(0.);
  float glass=smoothstep(W,W-.003,d);o+=glass*(vec3(.030,.034,.045)+.10*pow(d/W,3.))+vec3(.16)*exp(-pow((r-R-.009)/.0022,2.))*.55;
  float fl=.94+.06*sin(t*47.)*sin(t*5.3);float run=on*pow(.5+.5*cos((u*3.-t*.55)*6.28318),10.);
  o+=full*glass*(k*1.05+.10)*fl;o+=full*hot(k,.72)*exp(-pow(d/.0068,2.))*(.95+.8*run)*fl;
  float g=exp(-td*26.)*.55+exp(-td*7.5)*.26+exp(-td*2.6)*.07;o+=k*g*fl*(1.+.45*run);
  float hd=length(c-e);if(lv<.995)o+=hot(B,.7)*(.00042/(hd*hd+.00022))*(.35+.3*on*sin(t*4.)*.5+.2*on);
  return o;
}
void main(){
  vec2 p=pos();float F=-.52;vec2 C=vec2(0.,.06);
  float sm=fbm(p*vec2(2.4,1.8)+vec2(t*.05,t*.02));
  vec3 col=vec3(.007,.007,.013)+mix(acc,par(),p.x+.5)*.055*sm;
  if(p.y>F){
    float br=.5+.5*sin(p.y*92.);float wall=smoothstep(.96,1.,br)*.5;vec2 bq=vec2(p.x*9.+.5*floor(p.y*92./6.28318),0.);wall+=smoothstep(.965,.99,abs(fract(bq.x)-.5)*2.)*.35;
    vec3 l=tubo(p-C);col+=l;col*=1.-.20*wall*smoothstep(.02,.10,abs(length(p-C)-.315));
  }else{
    float dp=F-p.y;float rip=(ns(vec2(p.x*20.,dp*70.-t*.7))-.5)*.018+(ns(vec2(p.x*60.,dp*170.+t*1.1))-.5)*.006;
    vec2 m=vec2(p.x+rip*(.5+dp*2.),F+dp*1.12+rip);vec3 l=vec3(0.);float jt=h2(gl_FragCoord.xy)-.5;for(int i=0;i<7;i++){float z=float(i-3)+jt;l+=tubo(m+vec2(z*.004,z*.016*(1.+dp*3.))-C);}
    float puddle=.35+.65*smoothstep(.38,.62,fbm(vec2(p.x*4.,dp*9.)));
    col+=l*.143*.75*exp(-dp*1.9)*puddle;col+=vec3(.012);}
  col+=mix(acc,par(),p.x+.5)*.10*exp(-abs(p.y-F)*22.)*(.4+.6*lv);
  for(int i=0;i<12;i++){float f=float(i);float ph=fract(t*.035*(.5+h1(f))+h1(f+9.));vec2 q=vec2((h1(f)-.5)*1.+.03*sin(t*.6+f),mix(F,1.1,ph));float l=length(p-q);col+=hot(acc,.4)*.000016/(l*l+.00002)*sin(ph*3.14)*.6;}
  gl_FragColor=fin(col);
}

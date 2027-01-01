// El auto y el lugar se encienden de un lado al otro según la carga
uniform sampler2D img;uniform vec2 ims;
void main(){
  vec2 uv=gl_FragCoord.xy/res;float sa=res.x/res.y,ia=ims.x/ims.y;vec2 q=uv-.5;if(sa<ia)q.x*=sa/ia;else q.y*=ia/sa;q+=.5;
  vec2 w=vec2(q.x,1.-q.y);
  vec3 c=texture2D(img,w).rgb;float l=dot(c,vec3(.3,.59,.11));
  vec3 dk=mix(vec3(l),c,.35)*vec3(.55,.66,.92);dk=min(dk,vec3(.55))*.34;                   // apagado
  float u=(w.x-.05)/.90;float f=mix(-.03,1.10,lv);float wob=.006*sin(w.y*26.+t*2.)+.010*(ns(vec2(w.y*14.,t*.8))-.5);
  float m=smoothstep(f+.012,f-.030,u+wob);
  float cy=abs(c.b-.0);float azul=smoothstep(.10,.30,min(c.b,c.g)-c.r)*smoothstep(.45,.9,c.b);
  float be=.5+.5*sin(t*2.4);vec3 li=c*(1.02+.10*on*be);li+=acc*azul*(.25+.55*be*on)+azul*.10;li=mix(li,li*(acc*.9+.55),azul*.55);
  float run=exp(-pow((u-(f+.15)*fract(t*.32)*1.15)/.045,2.))*on;li*=1.+.55*run*smoothstep(.05,.45,l)*smoothstep(.48,.52,w.y)*smoothstep(.70,.66,w.y);
  vec3 col=mix(dk,li,m);
  float body=smoothstep(.30,.50,w.y)*smoothstep(.86,.66,w.y);float ed=u+wob-f+.008;
  if(lv<.995)col+=(hot(acc,.6)*exp(-pow(ed/.0035,2.))*.9+acc*exp(-abs(ed)*16.)*.42)*body*(.75+.25*on*sin(t*5.));
  // celdas de batería en el piso
  vec2 b=vec2(w.x-.5,(w.y-.752)*(res.y/res.x)*(sa<ia?1.:sa/ia));float cell=(b.x+.34)/.68*12.;float id=floor(cell);
  if(cell>0.&&cell<12.){float d=box(vec2((fract(cell)-.5)*.68/12.,b.y),vec2(.0225,.011),.005);float fu=step((id+.5)/12.,lv);float nx=on*step(fu,.5)*step((id-.5)/12.,lv)*be;
    float k=max(fu,nx);col=mix(col,mix(vec3(.10,.12,.16),hot(acc,.18),k),smoothstep(.001,-.001,d)*.92);col+=acc*k*.20*exp(-max(d,0.)*130.);}
  col*=mix(1.,.62,exp(-pow((w.y-.335)/.085,2.)-pow((w.x-.5)/.30,2.)));                     // detrás del número
  gl_FragColor=fin(col*.92);
}

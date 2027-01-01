// Toque de carga sobre el fondo animado: una ola de luz que sube y el porcentaje un momento. Sale con alfa premultiplicado.
uniform sampler2D img;uniform vec2 ims;   // texto blanco y su tamaño, en anchos de pantalla
void main(){
  vec2 p=pos();float h=.5*res.y/res.x;float s=t;
  float f=-h-.15+(2.*h+.5)*(1.-pow(1.-clamp(s/2.3,0.,1.),1.7));float y=p.y+.16*p.x*p.x*2.+.018*sin(p.x*9.+s*3.)+.010*sin(p.x*21.-s*4.);float d=y-f;
  float n=.6+.8*fbm(vec2(p.x*6.,p.y*4.-s*1.5));
  float wave=exp(-pow(d/.012,2.))*.85+exp(-pow(d/.06,2.))*.42+step(d,0.)*exp(d*3.4)*.30*n;wave*=smoothstep(2.5,1.8,s);
  float base=exp(-(p.y+h)*3.2)*.45*smoothstep(0.,.25,s)*smoothstep(3.9,2.6,s);
  vec3 c=acc*(wave+base)+vec3(1.)*exp(-pow(d/.006,2.))*.35*smoothstep(2.5,1.8,s);float sp=0.;
  for(int i=0;i<12;i++){float k=float(i);float ph=clamp((s-.15-.9*h1(k))/1.8,0.,1.);vec2 q=vec2((h1(k+3.)-.5)*.95+.02*sin(s*3.+k),mix(-h,h*.5,ph*(.5+.5*h1(k+8.))));float l=length(p-q);sp+=.00007/(l*l+.00006)*sin(ph*3.14159);}
  c+=hot(acc,.5)*sp*.5;
  float a=clamp(max(max(c.r,c.g),c.b)*.55,0.,.8);
  float k=smoothstep(.45,.85,s)*smoothstep(4.1,3.5,s);vec2 q=(p-vec2(0.,-.36))/ims;
  float sh=exp(-pow(length((p-vec2(0.,-.36))*vec2(1.,1.7))/.20,2.))*k*.45;a=max(a,sh);
  if(abs(q.x)<.5&&abs(q.y)<.5){float g=texture2D(img,vec2(q.x+.5,.5-q.y)).a*k;c=mix(c,vec3(1.),g);a=max(a,g);}
  gl_FragColor=vec4(min(c,vec3(1.)),a);
}

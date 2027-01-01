precision highp float;
uniform vec2 res;      // tamaño del dibujo
uniform float t;       // segundos
uniform float lv;      // batería, de 0 a 1
uniform float on;      // 1 si está cargando
uniform vec3 acc;      // color elegido
float h1(float n){return fract(sin(n*12.9898)*43758.5453);}
float h2(vec2 p){p=fract(p*vec2(123.34,345.45));p+=dot(p,p+34.345);return fract(p.x*p.y);}
float ns(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h2(i),h2(i+vec2(1,0)),f.x),mix(h2(i+vec2(0,1)),h2(i+1.),f.x),f.y);}
float fbm(vec2 p){float s=0.,a=.5;for(int i=0;i<4;i++){s+=a*ns(p);p=mat2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
float box(vec2 p,vec2 b,float r){vec2 q=abs(p)-b+r;return length(max(q,0.))+min(max(q.x,q.y),0.)-r;}
vec3 hot(vec3 c,float k){return mix(c,vec3(1.),k);}
vec3 turn(vec3 c,float a){vec3 k=vec3(.57735);return clamp(c*cos(a)+cross(k,c)*sin(a)+k*dot(k,c)*(1.-cos(a)),0.,1.);}
vec3 par(){return turn(acc,acc.r>acc.b&&acc.g>acc.b?-.75:1.1);}   // el segundo color
vec2 pos(){return (gl_FragCoord.xy-.5*res)/res.x;}   // ancho de -.5 a .5; arriba es positivo
vec4 fin(vec3 c){c=c/(1.+c*.35)*1.22;c+=(h2(gl_FragCoord.xy+fract(t)*61.)-.5)/160.;return vec4(c,1.);}

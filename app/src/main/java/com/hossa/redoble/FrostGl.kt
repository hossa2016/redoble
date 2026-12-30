package com.hossa.redoble

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Un cristal en la pantalla: rectángulo de la tarjeta y radio de sus esquinas, en píxeles (origen arriba a la izquierda). */
class FrostZone(val l: Float, val t: Float, val r: Float, val b: Float, val radius: Float)

/**
 * Vidrio esmerilado del fondo animado (en prueba): la escena se dibuja otra vez en pequeño, se desenfoca
 * ahí (barato) y se pega solo dentro de cada [FrostZone], con el borde curvado como una lente.
 * Todo se llama desde el hilo de dibujo, con el contexto de GL activo.
 */
internal class FrostGl {
    companion object { private const val DOWN = 6 }   // la copia pequeña mide 1/6 de la pantalla
    private var blur = 0; private var glass = 0
    private val tex = IntArray(2); private val fbo = IntArray(2)
    private var w = 0; private var h = 0; private var sw = 0; private var sh = 0
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

    private val vs = "attribute vec2 a;varying vec2 v;void main(){v=a*.5+.5;gl_Position=vec4(a,0.,1.);}"
    // Coordenadas en píxeles: con precisión media no alcanzan en pantallas grandes
    private val prec = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"
    private val blurFs = prec + """varying vec2 v;uniform sampler2D tex;uniform vec2 dir;
        void main(){vec3 c=texture2D(tex,v).rgb*.2270270;
         c+=(texture2D(tex,v+dir*1.3846154).rgb+texture2D(tex,v-dir*1.3846154).rgb)*.3162162;
         c+=(texture2D(tex,v+dir*3.2307692).rgb+texture2D(tex,v-dir*3.2307692).rgb)*.0702703;
         gl_FragColor=vec4(c,1.);}"""
    private val glassFs = prec + """uniform sampler2D tex;uniform vec2 res;uniform vec4 box;uniform float rad;uniform float k;uniform float edge;
        void main(){vec2 p=gl_FragCoord.xy-box.xy;vec2 q=abs(p)-box.zw+rad;
         float d=length(max(q,0.))+min(max(q.x,q.y),0.)-rad;
         float m=clamp(.5-d,0.,1.)*k;if(m<=0.)discard;
         vec2 n=(q.x>0.&&q.y>0.)?normalize(q):(q.x>q.y?vec2(1.,0.):vec2(0.,1.));n*=vec2(p.x<0.?-1.:1.,p.y<0.?-1.:1.);
         float e=clamp(1.+d/edge,0.,1.);vec2 uv=(gl_FragCoord.xy-n*e*e*edge*1.6)/res;
         gl_FragColor=vec4(texture2D(tex,clamp(uv,0.,1.)).rgb,m);}"""

    fun init(): Boolean { blur = link(blurFs); glass = link(glassFs); return blur != 0 && glass != 0 }

    fun size(width: Int, height: Int): Boolean {
        if (width == w && height == h && fbo[0] != 0) return true
        free(); w = width; h = height; sw = (w / DOWN).coerceAtLeast(1); sh = (h / DOWN).coerceAtLeast(1)
        GLES20.glGenTextures(2, tex, 0); GLES20.glGenFramebuffers(2, fbo, 0)
        var ok = true
        for (i in 0..1) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[i])
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, sw, sh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[i])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex[i], 0)
            ok = ok && GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (!ok) free()
        return ok
    }

    /**
     * Pega los cristales sobre lo ya dibujado en pantalla. [scene] dibuja la escena en el destino activo,
     * al tamaño que recibe. [k]: cuánto se nota (0 a 1). [dx]: corrimiento por la página del inicio, en píxeles.
     */
    fun draw(zones: List<FrostZone>, k: Float, dx: Float, dp: Float, scene: (Int, Int) -> Unit) {
        val seen = zones.filter { it.r + dx > 0 && it.l + dx < w }
        if (seen.isEmpty() || k <= 0f || fbo[0] == 0) return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0]); scene(sw, sh)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(blur); bindQuad(blur)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(blur, "tex"), 0)
        val dir = GLES20.glGetUniformLocation(blur, "dir")
        // Tres vueltas cada vez más anchas: desenfoque suave sin muestrear mucho
        for (spread in floatArrayOf(1f, 1.6f, 2.2f)) {
            pass(0, 1) { GLES20.glUniform2f(dir, spread / sw, 0f) }
            pass(1, 0) { GLES20.glUniform2f(dir, 0f, spread / sh) }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(glass); bindQuad(glass)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        fun u(n: String) = GLES20.glGetUniformLocation(glass, n)
        GLES20.glUniform1i(u("tex"), 0); GLES20.glUniform2f(u("res"), w.toFloat(), h.toFloat())
        GLES20.glUniform1f(u("k"), k.coerceIn(0f, 1f)); GLES20.glUniform1f(u("edge"), 14f * dp)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
        val box = u("box"); val rad = u("rad")
        for (z in seen) {
            val x0 = z.l + dx; val x1 = z.r + dx; val y0 = h - z.b; val y1 = h - z.t   // en GL la y crece hacia arriba
            val l = x0.toInt().coerceIn(0, w); val b = y0.toInt().coerceIn(0, h)
            GLES20.glScissor(l, b, (x1.toInt() + 1).coerceIn(0, w) - l, (y1.toInt() + 1).coerceIn(0, h) - b)
            GLES20.glUniform4f(box, (x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / 2, (y1 - y0) / 2)
            GLES20.glUniform1f(rad, z.radius)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST); GLES20.glDisable(GLES20.GL_BLEND)
    }

    private inline fun pass(from: Int, to: Int, set: () -> Unit) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[to]); GLES20.glViewport(0, 0, sw, sh)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[from])
        set(); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }
    private fun bindQuad(p: Int) {
        val a = GLES20.glGetAttribLocation(p, "a"); GLES20.glEnableVertexAttribArray(a)
        GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 0, quad)
    }
    private fun free() {
        if (fbo[0] != 0) { GLES20.glDeleteFramebuffers(2, fbo, 0); GLES20.glDeleteTextures(2, tex, 0) }
        fbo.fill(0); tex.fill(0)
    }
    private fun link(f: String): Int {
        fun sh(type: Int, src: String) = GLES20.glCreateShader(type).also { GLES20.glShaderSource(it, src); GLES20.glCompileShader(it) }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, sh(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(p, sh(GLES20.GL_FRAGMENT_SHADER, f)); GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        return if (ok[0] != 0) p else 0
    }
}

package com.hossa.redoble

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Suaviza el fondo animado: la escena se dibuja en pequeño, se desenfoca ahí (barato) y se estira a toda
 * la pantalla. Todo se llama desde el hilo de dibujo, con el contexto de GL activo.
 */
internal class SoftenGl {
    companion object {
        private const val DOWN = 4   // la copia pequeña mide 1/4 de la pantalla
        /** Vueltas de desenfoque de cada intensidad, cada vez más anchas. */
        private val ROUNDS = arrayOf(floatArrayOf(), floatArrayOf(1f, 1.5f), floatArrayOf(1f, 2f, 3f), floatArrayOf(1f, 2f, 3.2f, 4.6f))
    }
    private var blur = 0; private var full = 0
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
    // Un poco de ruido al estirar: sin él, los degradados oscuros se ven a franjas
    private val fullFs = prec + """varying vec2 v;uniform sampler2D tex;uniform float k;
        void main(){float n=fract(sin(dot(gl_FragCoord.xy,vec2(12.9898,78.233)))*43758.5453)-.5;
         gl_FragColor=vec4(texture2D(tex,v).rgb+n/255.,k);}"""

    fun init(): Boolean { blur = link(blurFs); full = link(fullFs); return blur != 0 && full != 0 }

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
     * Pinta la escena suavizada sobre la pantalla. [scene] dibuja la escena en el destino activo, al tamaño
     * que recibe. [level]: intensidad ([Soften]). [k]: cuánto tapa a lo ya dibujado (0 a 1); con 1 lo tapa todo.
     */
    fun draw(level: Int, k: Float, scene: (Int, Int) -> Unit) {
        if (level <= 0 || k <= 0f || fbo[0] == 0) return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0]); scene(sw, sh)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(blur); bindQuad(blur)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(blur, "tex"), 0)
        val dir = GLES20.glGetUniformLocation(blur, "dir")
        for (spread in ROUNDS[level.coerceAtMost(ROUNDS.size - 1)]) {
            pass(0, 1) { GLES20.glUniform2f(dir, spread / sw, 0f) }
            pass(1, 0) { GLES20.glUniform2f(dir, 0f, spread / sh) }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(full); bindQuad(full)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glUniform1i(GLES20.glGetUniformLocation(full, "tex"), 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(full, "k"), k.coerceIn(0f, 1f))
        if (k < 1f) { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA) }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisable(GLES20.GL_BLEND)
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

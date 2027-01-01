package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Un dibujo de `assets/carga` en la GPU. Todo se llama desde el hilo que tiene el contexto de GL. */
internal class ChargeProgram(private val ctx: Context, private val name: String) {
    private var prog = 0; private var attr = 0; private var tex = 0
    private val uni = HashMap<String, Int>()
    private fun u(n: String) = uni.getOrPut(n) { GLES20.glGetUniformLocation(prog, n) }
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }
    private var imgW = 1f; private var imgH = 1f

    /** Falso si este teléfono no pudo compilarlo (se queda la imagen fija). */
    fun init(): Boolean {
        fun read(f: String) = ctx.assets.open("carga/$f.glsl").bufferedReader().use { it.readText() }
        prog = link(name, read("comun") + read(name)); if (prog == 0) return false
        attr = GLES20.glGetAttribLocation(prog, "a")
        if (name == "auto") {
            val b = ctx.assets.open("carga/auto.webp").use { BitmapFactory.decodeStream(it) } ?: return false
            image(b, b.width.toFloat(), b.height.toFloat()); b.recycle()
        }
        return true
    }

    fun image(b: Bitmap, w: Float, h: Float) {
        if (tex == 0) tex = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        for (k in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_CLAMP_TO_EDGE)
        for (k in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_LINEAR)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0); imgW = w; imgH = h
    }

    fun draw(w: Int, h: Int, t: Float, level: Float, on: Float, color: Int, over: Boolean = false) {
        GLES20.glViewport(0, 0, w, h); GLES20.glUseProgram(prog)
        if (over) { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA) } else GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glEnableVertexAttribArray(attr); GLES20.glVertexAttribPointer(attr, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glUniform2f(u("res"), w.toFloat(), h.toFloat()); GLES20.glUniform1f(u("t"), t); GLES20.glUniform1f(u("lv"), level); GLES20.glUniform1f(u("on"), on)
        GLES20.glUniform3f(u("acc"), Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f)
        if (tex != 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glUniform1i(u("img"), 0); GLES20.glUniform2f(u("ims"), imgW, imgH)
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        if (over) GLES20.glDisable(GLES20.GL_BLEND)
    }

    companion object {
        fun link(name: String, f: String): Int {
            fun sh(type: Int, src: String): Int {
                val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
                val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
                if (ok[0] == 0) { ErrorLog.quiet(IllegalStateException(GLES20.glGetShaderInfoLog(s)), "ChargeGl:$name"); return 0 }
                return s
            }
            val v = sh(GLES20.GL_VERTEX_SHADER, "attribute vec2 a;varying vec2 v;void main(){v=a*.5+.5;gl_Position=vec4(a,0.,1.);}"); val s = sh(GLES20.GL_FRAGMENT_SHADER, f)
            if (v == 0 || s == 0) return 0
            val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, s); GLES20.glLinkProgram(p)
            val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            return if (ok[0] == 0) 0 else p
        }
    }
}

/**
 * La animación de carga encima del fondo animado. Se dibuja a 6/10 del tamaño y se estira (casi no se nota y gasta un tercio);
 * el número va aparte, nítido. [k] es cuánto se ve, de 0 a 1.
 */
internal class ChargeLayer(private val ctx: Context, val style: Charge.Style) {
    private val art = ChargeProgram(ctx, style.id); private var blit = 0; private var fbo = 0; private var out = 0; private var words = 0
    private var fw = 0; private var fh = 0
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

    fun init(): Boolean {
        if (!art.init()) return false
        blit = ChargeProgram.link("blit", "precision mediump float;varying vec2 v;uniform sampler2D img;uniform float k;uniform float up;void main(){gl_FragColor=texture2D(img,vec2(v.x,mix(v.y,1.-v.y,up)))*k;}")
        return blit != 0
    }
    /** El número y el tiempo que falta, en un dibujo del alto y ancho de la pantalla. */
    fun words(b: Bitmap) { words = texture(words); GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0); b.recycle() }

    fun draw(w: Int, h: Int, t: Float, level: Float, color: Int, k: Float) {
        val nw = (w * 0.6f).toInt().coerceAtLeast(1); val nh = (h * 0.6f).toInt().coerceAtLeast(1)
        if (nw != fw || nh != fh) {
            fw = nw; fh = nh; out = texture(out); GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, fw, fh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            if (fbo == 0) fbo = IntArray(1).also { GLES20.glGenFramebuffers(1, it, 0) }[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, out, 0)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo); art.draw(fw, fh, t, level, 1f, color); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, w, h); GLES20.glUseProgram(blit); GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        put(out, k, 0f); if (words != 0) put(words, k, 1f); GLES20.glDisable(GLES20.GL_BLEND)
    }
    private fun put(tex: Int, k: Float, up: Float) {
        val a = GLES20.glGetAttribLocation(blit, "a"); GLES20.glEnableVertexAttribArray(a); GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(blit, "img"), 0); GLES20.glUniform1f(GLES20.glGetUniformLocation(blit, "k"), k); GLES20.glUniform1f(GLES20.glGetUniformLocation(blit, "up"), up)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }
    private fun texture(old: Int): Int {
        val t = if (old != 0) old else IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
        for (q in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, q, GLES20.GL_CLAMP_TO_EDGE)
        for (q in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, q, GLES20.GL_LINEAR)
        return t
    }
}

/** Contexto de GL sobre una superficie o, sin ella, en memoria (para las pruebas). */
internal class ChargeEgl(surface: Any?, w: Int = 1, h: Int = 1) {
    private val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY).also { val v = IntArray(2); EGL14.eglInitialize(it, v, 0, v, 1) }
    private val cfg = arrayOfNulls<EGLConfig>(1).also {
        EGL14.eglChooseConfig(dpy, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, if (surface == null) EGL14.EGL_PBUFFER_BIT else EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE), 0, it, 0, 1, IntArray(1), 0)
    }[0]
    private val glc = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
    private val srf = if (surface == null) EGL14.eglCreatePbufferSurface(dpy, cfg, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
        else EGL14.eglCreateWindowSurface(dpy, cfg, surface, intArrayOf(EGL14.EGL_NONE), 0)
    val ok = EGL14.eglMakeCurrent(dpy, srf, srf, glc)
    fun show() = EGL14.eglSwapBuffers(dpy, srf)
    /** Sin cerrar la pantalla de EGL: es la misma del fondo animado, que puede estar dibujando. */
    fun release() {
        EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(dpy, srf); EGL14.eglDestroyContext(dpy, glc); EGL14.eglReleaseThread()
    }
}

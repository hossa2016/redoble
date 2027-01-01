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
        prog = link(read("comun") + read(name)); if (prog == 0) return false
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

    private fun link(f: String): Int {
        fun sh(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) { ErrorLog.quiet(IllegalStateException(GLES20.glGetShaderInfoLog(s)), "ChargeGl:$name"); return 0 }
            return s
        }
        val v = sh(GLES20.GL_VERTEX_SHADER, "attribute vec2 a;void main(){gl_Position=vec4(a,0.,1.);}"); val s = sh(GLES20.GL_FRAGMENT_SHADER, f)
        if (v == 0 || s == 0) return 0
        val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, s); GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        return if (ok[0] == 0) 0 else p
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

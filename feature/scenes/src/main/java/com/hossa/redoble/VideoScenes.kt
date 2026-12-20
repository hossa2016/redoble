package com.hossa.redoble

import com.hossa.redoble.scenes.R

/** Escenas de video real. [over]: capa delantera opcional (se mezcla en modo "pantalla"). */
object VideoScenes {
    class Info(val id: String, val name: String, val desc: String, val base: String, val over: String? = null, val fire: Boolean = false,
               val cat: String? = null, val thumbFile: String? = null) {
        /** Viene del catálogo de internet ([Catalog]). */
        val remote get() = thumbFile != null || cat != null
    }
    val ALL = listOf(
        Info("fogata", "Fogata", "Fogata real con chispas por delante y la luz del fuego", "vid_fogata", "vid_chispas", true),
        Info("brasero", "Brasero", "Fuego intenso con chispas al frente y resplandor cálido", "vid_brasero", "vid_chispas", true),
        Info("chispas", "Chispas", "Brasas volando en la oscuridad", "vid_chispas", null, true),
        Info("ciudad", "Lluvia y ciudad", "Gotas en el vidrio y luces de ciudad desenfocadas", "vid_ciudad"),
        Info("cafe", "Lluvia y café", "Ventana con lluvia, neón y el vapor de un café", "vid_cafe"),
        Info("ventana", "Ventana gris", "Lluvia fuerte resbalando por el vidrio", "vid_ventana"),
        Info("bateria", "Tambores", "Tambores entre humo y luz de fuego, con chispas", "vid_bateria", "vid_chispas", true),
        Info("concierto", "Concierto", "Luces rojas y lluvia de papelitos sobre el público", "vid_concierto"),
        Info("neon", "Neón y lluvia", "Gotas en el vidrio con reflejos de neón y luces flotando", "vid_neon", "vid_luces"),
        Info("cristal", "Iridiscente", "Vidrio iridiscente que fluye con reflejos de arcoíris", "vid_cristal"),
        Info("oro", "Polvo de oro", "Partículas doradas que suben sobre negro", "vid_oro"),
        Info("luces", "Luces flotantes", "Puntos de luz azul y ámbar flotando en la oscuridad", "vid_luces"),
        Info("aurora", "Aurora boreal", "Aurora verde y magenta sobre los pinos, con copos al frente", "vid_aurora", "vid_copos"),
        Info("nieve", "Nieve", "Copos cayendo sobre un claro del bosque", "vid_nieve"),
        Info("hojas", "Hojas y gotas", "Hojas verdes con gotas de lluvia", "vid_hojas"),
        Info("estallido", "Estallido", "Vidrio que estalla y cambia de color", "vid_estallido"),
        Info("ambar", "Vidrio ámbar", "Vidrio quebrado con luces cálidas y brasas al frente", "vid_ambar", "vid_brasas", true),
        Info("escenario", "Reflectores", "Luces sobre el público en un concierto de noche", "vid_escenario"),
        Info("ondas", "Ondas de luz", "Ondas de luz turquesa con polvo brillante al frente", "vid_ondas", "vid_copos"),
        Info("agua", "Agua", "Superficie del mar moviéndose en calma", "vid_agua"),
        Info("brasas", "Brasas", "Chispas naranjas saltando en la oscuridad", "vid_brasas", null, true),
    )
    /** Categorías del catálogo (clave, nombre visible). */
    val CATEGORIES = listOf("fuego" to "Fuego", "lluvia" to "Lluvia", "musica" to "Música", "luz" to "Luz", "naturaleza" to "Naturaleza")
    private val CAT_OF = mapOf(
        "fogata" to "fuego", "brasero" to "fuego", "chispas" to "fuego", "brasas" to "fuego",
        "ciudad" to "lluvia", "cafe" to "lluvia", "ventana" to "lluvia", "neon" to "lluvia",
        "bateria" to "musica", "concierto" to "musica", "escenario" to "musica",
        "cristal" to "luz", "oro" to "luz", "luces" to "luz", "estallido" to "luz", "ambar" to "luz", "ondas" to "luz",
        "aurora" to "naturaleza", "nieve" to "naturaleza", "hojas" to "naturaleza", "agua" to "naturaleza")
    fun category(id: String) = CAT_OF[id] ?: remote.firstOrNull { it.id == id }?.cat ?: ""

    /** Escenas del catálogo de internet (ya validadas por [Catalog]); vacío si nunca llegó. */
    @Volatile var remote: List<Info> = emptyList()
    /** Todas las escenas para elegir: las de la app y las del catálogo. */
    fun all(): List<Info> = ALL + remote

    /** Escena con un video propio del usuario (guardado en la app). */
    val PROPIO = Info("propio", "Mi video", "Tu propio clip como fondo animado", "propio")
    fun find(id: String) = if (id == "propio") PROPIO else ALL.firstOrNull { it.id == id } ?: remote.firstOrNull { it.id == id } ?: ALL[0]
    /** Miniatura (un cuadro del video, con su capa delantera) para elegir la escena. */
    private val THUMBS = mapOf(
        "fogata" to R.drawable.thumb_fogata,
        "brasero" to R.drawable.thumb_brasero,
        "chispas" to R.drawable.thumb_chispas,
        "ciudad" to R.drawable.thumb_ciudad,
        "cafe" to R.drawable.thumb_cafe,
        "ventana" to R.drawable.thumb_ventana,
        "bateria" to R.drawable.thumb_bateria,
        "concierto" to R.drawable.thumb_concierto,
        "neon" to R.drawable.thumb_neon,
        "cristal" to R.drawable.thumb_cristal,
        "oro" to R.drawable.thumb_oro,
        "luces" to R.drawable.thumb_luces,
        "aurora" to R.drawable.thumb_aurora,
        "nieve" to R.drawable.thumb_nieve,
        "hojas" to R.drawable.thumb_hojas,
        "estallido" to R.drawable.thumb_estallido,
        "ambar" to R.drawable.thumb_ambar,
        "brasas" to R.drawable.thumb_brasas,
        "escenario" to R.drawable.thumb_escenario,
        "ondas" to R.drawable.thumb_ondas,
        "agua" to R.drawable.thumb_agua
    )
    fun thumb(id: String): Int? = THUMBS[id]
    /** Pone la miniatura de la escena (de la app o del catálogo); false si no hay ninguna todavía. */
    fun setThumb(v: android.widget.ImageView, id: String): Boolean {
        THUMBS[id]?.let { v.setImageResource(it); return true }
        val bmp = remote.firstOrNull { it.id == id }?.thumbFile?.let { Catalog.thumb(v.context, it) } ?: return false
        v.setImageBitmap(bmp); return true
    }
}

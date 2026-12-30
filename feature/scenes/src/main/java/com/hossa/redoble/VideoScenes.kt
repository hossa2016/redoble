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
        // Cristal: hechos para Prisma con herramientas/fondos/cristal.py (por fórmula, sin material de terceros)
        Info("acanalado", "Vidrio acanalado", "Luces de amanecer que se quiebran en un vidrio con estrías", "vid_acanalado"),
        Info("gotas", "Gotas de vidrio", "Gotas transparentes que flotan, se juntan y se separan", "vid_gotas"),
        Info("pliegues", "Pliegues de hielo", "Vidrio azul que se dobla despacio, como seda", "vid_pliegues"),
        Info("seda_lila", "Seda lila", "Pliegues de vidrio lila y rosa que se mueven despacio", "vid_seda_lila"),
        Info("facetas", "Cristal tallado", "Facetas de cobre y una luz que les da la vuelta", "vid_facetas"),
        Info("anillos", "Medianoche", "Aros de luz fina sobre negro, suave con la batería", "vid_anillos"),
    )
    /** Categorías del catálogo (clave, nombre visible). */
    val CATEGORIES = listOf("cristal" to "Cristal", "fuego" to "Fuego", "lluvia" to "Lluvia", "musica" to "Música", "luz" to "Luz", "naturaleza" to "Naturaleza")
    private val CAT_OF = mapOf(
        "fogata" to "fuego", "brasero" to "fuego", "chispas" to "fuego", "brasas" to "fuego",
        "ciudad" to "lluvia", "cafe" to "lluvia", "ventana" to "lluvia", "neon" to "lluvia",
        "acanalado" to "cristal", "gotas" to "cristal", "pliegues" to "cristal", "seda_lila" to "cristal", "facetas" to "cristal", "anillos" to "cristal",
        "bateria" to "musica", "escenario" to "musica",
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
        "agua" to R.drawable.thumb_agua,
        "acanalado" to R.drawable.thumb_acanalado,
        "gotas" to R.drawable.thumb_gotas,
        "pliegues" to R.drawable.thumb_pliegues,
        "seda_lila" to R.drawable.thumb_seda_lila,
        "facetas" to R.drawable.thumb_facetas,
        "anillos" to R.drawable.thumb_anillos
    )
    fun thumb(id: String): Int? = THUMBS[id]
    /** Pone la miniatura de la escena (de la app o del catálogo); false si no hay ninguna todavía. */
    fun setThumb(v: android.widget.ImageView, id: String): Boolean {
        THUMBS[id]?.let { v.setImageResource(it); return true }
        val bmp = remote.firstOrNull { it.id == id }?.thumbFile?.let { Catalog.thumb(v.context, it) } ?: return false
        v.setImageBitmap(bmp); return true
    }
}

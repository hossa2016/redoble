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
        // Realistas: imágenes generadas para Prisma y animadas con herramientas/fondos/ (reales.py, paisajes.py, bucle.py).
        // Se descargan al ponerlas (ver [VideoStore.REAL])
        Info("r_fogata", "Fogata de luna", "Llamas vivas, chispas y su reflejo en el agua", "vid_real_fogata"),
        Info("r_lago", "Fogata del lago", "Fuego bajito a la orilla, con el lago al anochecer", "vid_real_lago"),
        Info("r_brasas", "Carbón encendido", "Brasas que laten y chispas que suben", "vid_real_brasas"),
        Info("r_ciudad", "Calle de neón", "Lluvia sobre el asfalto con luces azules, rojas y rosa", "vid_real_ciudad"),
        Info("r_ventana", "Gotas en la ventana", "Gotas que resbalan por el vidrio frente a la ciudad", "vid_real_ventana"),
        Info("r_vinilo", "Vinilo", "Un disco girando con luz cálida en los surcos", "vid_real_vinilo"),
        Info("r_bateria", "Batería en escena", "Batería entre humo y luces azul y roja", "vid_real_bateria"),
        Info("r_guitarra", "Guitarra acústica", "Una luz tibia que recorre la madera", "vid_real_guitarra"),
        Info("r_cuarzo", "Cuarzo", "Cristales sobre roca negra con luz por dentro", "vid_real_cuarzo"),
        Info("r_geoda", "Geoda", "Cristales azules que se encienden y se reflejan en el agua", "vid_real_geoda"),
        Info("r_leon", "León", "Un león que respira tranquilo bajo las estrellas", "vid_real_leon"),
        Info("r_tigre", "Tigre", "Un tigre descansando junto al agua", "vid_real_tigre"),
        Info("r_pantera", "Pantera", "Ojos encendidos en la selva de noche", "vid_real_pantera"),
        Info("r_lobo", "Lobo y luna", "Un lobo aullando, niebla azul y una cascada", "vid_real_lobo"),
        Info("r_buho", "Búho", "Un búho despierto en el bosque con niebla", "vid_real_buho"),
        Info("r_gato", "Gato negro", "Un gato junto a un farol que parpadea", "vid_real_gato"),
        Info("r_artico", "Zorro ártico", "Un zorro blanco dormido mientras nieva", "vid_real_artico"),
        Info("r_zorro", "Zorro dormido", "Un zorro durmiendo entre hongos y luciérnagas", "vid_real_zorro"),
        Info("r_ciervo", "Ciervo", "Un ciervo en la montaña con luna y niebla", "vid_real_ciervo"),
        Info("r_ballena", "Ballena", "Una ballena que flota entre rayos de luz y corales", "vid_real_ballena"),
        Info("r_playa", "Mar luminoso", "Olas que brillan en azul sobre la arena oscura", "vid_real_playa"),
        Info("r_olivo", "Olivo y estrellas", "Un árbol viejo frente al mar con el cielo estrellado", "vid_real_olivo"),
        Info("r_ancla", "Ancla hundida", "Fondo del mar con medusas, peces y burbujas", "vid_real_ancla"),
        Info("r_bote", "Bote en el lago", "Agua transparente que mece un bote de madera", "vid_real_bote"),
        Info("r_niebla", "Muelle con niebla", "Un farol encendido y la niebla sobre el lago", "vid_real_niebla"),
        Info("r_muelle", "Muelle al anochecer", "El mar moviéndose bajo un muelle viejo", "vid_real_muelle"),
        Info("r_puente", "Puente de piedra", "Un río que corre bajo el puente al amanecer", "vid_real_puente"),
        Info("r_luna", "Suelo lunar", "La superficie de la Luna, estrellas y un meteoro", "vid_real_luna"),
        Info("r_casa", "Casa japonesa", "Pétalos de cerezo cayendo frente a los faroles", "vid_real_casa"),
        Info("r_torii", "Torii y Vía Láctea", "Un arco frente al mar, estrellas y luciérnagas", "vid_real_torii"),
        Info("r_tren", "Tren nocturno", "Una locomotora de vapor cruzando el puente", "vid_real_tren"),
        Info("r_pozo", "Pozo encantado", "Un pozo que brilla en el bosque con luciérnagas", "vid_real_pozo"),
        Info("r_faro2", "Faro y estrellas", "El haz del faro sobre el mar y la Vía Láctea", "vid_real_faro2"),
        Info("r_faro", "Faro en la tormenta", "Olas rompiendo en las rocas y luz entre las nubes", "vid_real_faro"),
        Info("r_castillo", "Castillo en ruinas", "Una torre antigua con un farol y el cielo estrellado", "vid_real_castillo"),
        Info("r_molino", "Molino de agua", "Un arroyo entre piedras junto al molino", "vid_real_molino"),
        Info("r_cabana", "Cabaña de piedra", "Humo en la chimenea y luz en la ventana", "vid_real_cabana"),
        Info("r_vagon", "Vagón olvidado", "Un vagón viejo en el bosque con un farol", "vid_real_vagon"),
        Info("r_jardin", "Jardín secreto", "Hortensias lilas, faroles y luciérnagas", "vid_real_jardin"),
        Info("r_bicicleta", "Bicicleta y rosas", "Pétalos que caen junto a un muro de piedra", "vid_real_bicicleta"),
        Info("r_locomotora", "Locomotora", "Una máquina de vapor echando humo en la montaña", "vid_real_locomotora"),
        Info("r_cafe", "Café humeante", "Vapor que sube de una taza de café", "vid_real_cafe"),
    )
    /** Categorías del catálogo (clave, nombre visible). */
    val CATEGORIES = listOf("cristal" to "Cristal", "fuego" to "Fuego", "lluvia" to "Lluvia", "musica" to "Música", "animales" to "Animales", "lugares" to "Lugares", "naturaleza" to "Naturaleza", "luz" to "Luz")
    private val CAT_OF = mapOf(
        "fogata" to "fuego", "brasero" to "fuego", "chispas" to "fuego", "brasas" to "fuego",
        "ciudad" to "lluvia", "cafe" to "lluvia", "ventana" to "lluvia", "neon" to "lluvia",
        "acanalado" to "cristal", "gotas" to "cristal", "pliegues" to "cristal", "seda_lila" to "cristal", "facetas" to "cristal", "anillos" to "cristal",
        "bateria" to "musica", "escenario" to "musica",
        "cristal" to "luz", "oro" to "luz", "luces" to "luz", "estallido" to "luz", "ambar" to "luz", "ondas" to "luz",
        "aurora" to "naturaleza", "nieve" to "naturaleza", "hojas" to "naturaleza", "agua" to "naturaleza",
        "r_fogata" to "fuego", "r_lago" to "fuego", "r_brasas" to "fuego",
        "r_ciudad" to "lluvia", "r_ventana" to "lluvia",
        "r_vinilo" to "musica", "r_bateria" to "musica", "r_guitarra" to "musica",
        "r_cuarzo" to "cristal", "r_geoda" to "cristal",
        "r_leon" to "animales", "r_tigre" to "animales", "r_pantera" to "animales", "r_lobo" to "animales", "r_buho" to "animales", "r_gato" to "animales", "r_artico" to "animales", "r_zorro" to "animales", "r_ciervo" to "animales", "r_ballena" to "animales",
        "r_playa" to "naturaleza", "r_olivo" to "naturaleza", "r_ancla" to "naturaleza", "r_bote" to "naturaleza", "r_niebla" to "naturaleza", "r_muelle" to "naturaleza", "r_puente" to "naturaleza", "r_luna" to "naturaleza",
        "r_casa" to "lugares", "r_torii" to "lugares", "r_tren" to "lugares", "r_pozo" to "lugares", "r_faro2" to "lugares", "r_faro" to "lugares", "r_castillo" to "lugares", "r_molino" to "lugares", "r_cabana" to "lugares", "r_vagon" to "lugares", "r_jardin" to "lugares", "r_bicicleta" to "lugares", "r_locomotora" to "lugares", "r_cafe" to "lugares")
    /** Escenas realistas: van de primeras en su grupo. */
    fun real(id: String) = id.startsWith("r_")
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
        "anillos" to R.drawable.thumb_anillos,
        "r_fogata" to R.drawable.thumb_r_fogata,
        "r_lago" to R.drawable.thumb_r_lago,
        "r_brasas" to R.drawable.thumb_r_brasas,
        "r_ciudad" to R.drawable.thumb_r_ciudad,
        "r_ventana" to R.drawable.thumb_r_ventana,
        "r_vinilo" to R.drawable.thumb_r_vinilo,
        "r_bateria" to R.drawable.thumb_r_bateria,
        "r_guitarra" to R.drawable.thumb_r_guitarra,
        "r_cuarzo" to R.drawable.thumb_r_cuarzo,
        "r_geoda" to R.drawable.thumb_r_geoda,
        "r_leon" to R.drawable.thumb_r_leon,
        "r_tigre" to R.drawable.thumb_r_tigre,
        "r_pantera" to R.drawable.thumb_r_pantera,
        "r_lobo" to R.drawable.thumb_r_lobo,
        "r_buho" to R.drawable.thumb_r_buho,
        "r_gato" to R.drawable.thumb_r_gato,
        "r_artico" to R.drawable.thumb_r_artico,
        "r_zorro" to R.drawable.thumb_r_zorro,
        "r_ciervo" to R.drawable.thumb_r_ciervo,
        "r_ballena" to R.drawable.thumb_r_ballena,
        "r_playa" to R.drawable.thumb_r_playa,
        "r_olivo" to R.drawable.thumb_r_olivo,
        "r_ancla" to R.drawable.thumb_r_ancla,
        "r_bote" to R.drawable.thumb_r_bote,
        "r_niebla" to R.drawable.thumb_r_niebla,
        "r_muelle" to R.drawable.thumb_r_muelle,
        "r_puente" to R.drawable.thumb_r_puente,
        "r_luna" to R.drawable.thumb_r_luna,
        "r_casa" to R.drawable.thumb_r_casa,
        "r_torii" to R.drawable.thumb_r_torii,
        "r_tren" to R.drawable.thumb_r_tren,
        "r_pozo" to R.drawable.thumb_r_pozo,
        "r_faro2" to R.drawable.thumb_r_faro2,
        "r_faro" to R.drawable.thumb_r_faro,
        "r_castillo" to R.drawable.thumb_r_castillo,
        "r_molino" to R.drawable.thumb_r_molino,
        "r_cabana" to R.drawable.thumb_r_cabana,
        "r_vagon" to R.drawable.thumb_r_vagon,
        "r_jardin" to R.drawable.thumb_r_jardin,
        "r_bicicleta" to R.drawable.thumb_r_bicicleta,
        "r_locomotora" to R.drawable.thumb_r_locomotora,
        "r_cafe" to R.drawable.thumb_r_cafe,
    )
    fun thumb(id: String): Int? = THUMBS[id]
    /** Pone la miniatura de la escena (de la app o del catálogo); false si no hay ninguna todavía. */
    fun setThumb(v: android.widget.ImageView, id: String): Boolean {
        THUMBS[id]?.let { v.setImageResource(it); return true }
        val bmp = remote.firstOrNull { it.id == id }?.thumbFile?.let { Catalog.thumb(v.context, it) } ?: return false
        v.setImageBitmap(bmp); return true
    }
}

package com.hossa.redoble

/** Las dos versiones de la app: la de la tienda y la del autor (APK de prueba, que trae además los autos parecidos a modelos reales). */
object Edition {
    val OWN_CARS = setOf("r_naranja", "r_deriva", "r_verde", "r_montana", "r_cian", "r_rojo", "r_todoterreno")
    /** ¿Es la versión del autor? Lo fija la app al arrancar. */
    @Volatile var ownCars = false
}

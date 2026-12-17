package com.leacuvelo.sandbox.stripe.server

/** Claves leídas del entorno. Solo acepta modo test, para que el sandbox nunca pueda cobrar de verdad. */
class StripeKeys private constructor(val secret: String, val publishable: String) {

    companion object {
        private val SECRET_KEY = Regex("(sk|rk)_test_[A-Za-z0-9]+")
        private val PUBLISHABLE_KEY = Regex("pk_test_[A-Za-z0-9]+")

        fun fromEnv(env: Map<String, String>): StripeKeys {
            val secret = env["STRIPE_SECRET_KEY"].orEmpty().trim()
            val publishable = env["STRIPE_PUBLISHABLE_KEY"].orEmpty().trim()
            require(SECRET_KEY.matches(secret)) {
                "STRIPE_SECRET_KEY falta o no es una clave de test. Ver .env.example."
            }
            require(PUBLISHABLE_KEY.matches(publishable)) {
                "STRIPE_PUBLISHABLE_KEY falta o no es una clave de test. Ver .env.example."
            }
            return StripeKeys(secret, publishable)
        }
    }
}

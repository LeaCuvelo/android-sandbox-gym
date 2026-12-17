# android-sandbox-gym

Sandbox Android en Kotlin y Jetpack Compose para practicar integraciones. Cada módulo es una app independiente.

| Módulo | Qué es |
|---|---|
| `stripe-checkout` | App de checkout con Stripe en modo test |
| `stripe-server` | Backend local mínimo (Kotlin/JVM) que usa la app; es el único que ve la clave secreta |

## Probar el checkout

Requisitos: JDK 17 y Android SDK. Gradle baja la plataforma 37.1 si falta y la licencia está aceptada.

1. Copiar `.env.example` a `.env` y completar las dos claves de **test** del [dashboard de Stripe](https://dashboard.stripe.com/test/apikeys).
2. Levantar el backend:

   ```bash
   set -a; source .env; set +a
   ./gradlew :stripe-server:run
   ```

3. En otra terminal, con un emulador o dispositivo conectado:

   ```bash
   adb reverse tcp:8787 tcp:8787
   ./gradlew :stripe-checkout:installDebug
   ```

   `adb reverse` se pierde al reiniciar el dispositivo; hay que repetirlo.

[Tarjetas de prueba](https://docs.stripe.com/testing), con cualquier vencimiento futuro y CVC:

| Tarjeta | Resultado |
|---|---|
| `4242 4242 4242 4242` | Aprobada |
| `4000 0000 0000 0002` | Rechazada |
| `4000 0000 0000 9995` | Fondos insuficientes |

Tests: `./gradlew test`

## Cómo se evita cobrar doble

- **Un solo pago por orden.** El backend asocia cada orden a un único PaymentIntent, que Stripe cobra como máximo una vez. La relación se guarda en `stripe-server/data/` antes de que la app pueda pagar.
- **Creación idempotente.** Si se corta la red al crear el pago, la `Idempotency-Key` hace que Stripe devuelva el mismo.
- **La orden sobrevive al cierre de la app.** El id se guarda en disco y solo cambia con "Nueva orden", disponible cuando la anterior terminó.
- **Se consulta antes de reintentar.** El resultado de la hoja de Stripe no se toma como verdad. Si no se puede consultar el estado, la app no deja pagar.

Si cambiás de cuenta de Stripe con una orden en curso, la app avisa que el pago no existe y ofrece crear otra.

Límite conocido: si se borra `stripe-server/data/` con una orden a medio pagar, la protección depende solo de la `Idempotency-Key`, que Stripe puede descartar después de 24 horas.

## Historial de órdenes

Cada estado que confirma el backend se guarda en el dispositivo con Room y se ve en "Historial de órdenes".

- La UI depende de `OrderHistory`, en `domain`; Room queda dentro de `data`.
- El registro lo hace `RecordingPaymentRepository`, que envuelve al repositorio HTTP: el checkout no sabe que existe.
- No se guarda el client secret. Si falla la base local, el pago sigue igual.
- Muestra el último estado consultado: una orden vieja no se vuelve a consultar.

El esquema se exporta a `stripe-checkout/schemas/`. Al cambiar una entidad hay que subir la versión y agregar una migración.

## Claves

No hay ninguna clave en el repo ni en el APK, tampoco de test. El backend las lee del entorno, rechaza las que no sean de test y le pasa a la app solo la publicable. `.env` está en `.gitignore`.

## Roadmap

Solo Android, en este orden:

- [x] Checkout con Stripe: tarjeta, estados y reintentos
- [ ] 3D Secure en el flujo de Stripe: PaymentSheet ya resuelve el desafío; falta probarlo y cubrir abandono y autenticación fallida
- [ ] Google Pay dentro de PaymentSheet, en entorno de test
- [ ] Play Integrity: el veredicto se valida en el backend; requiere un proyecto de Google Cloud
- [ ] Certificate pinning contra el backend propio, que antes necesita HTTPS
- [ ] Módulo nuevo con el SDK de Mercado Pago

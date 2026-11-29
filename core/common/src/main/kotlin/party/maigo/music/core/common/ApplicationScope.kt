package party.maigo.music.core.common

import javax.inject.Qualifier

/** Qualifies the app-wide `CoroutineScope` provided by `AppModule`. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope

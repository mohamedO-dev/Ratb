package com.sabbeh.data.di

import javax.inject.Qualifier

/** Process-lifetime scope for work that must outlive a screen (model download). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

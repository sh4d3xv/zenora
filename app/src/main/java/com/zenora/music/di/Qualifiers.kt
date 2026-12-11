package com.zenora.music.di

import javax.inject.Qualifier

/** Application-lifetime scope for work that must outlive any screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

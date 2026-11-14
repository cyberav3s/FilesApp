package com.cyberav3s.core.common

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(val dispatcher: FilesDispatchers)

enum class FilesDispatchers { Default, IO }

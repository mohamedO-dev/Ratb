package com.sabbeh.domain.common

import java.time.Instant

fun interface IdGenerator {
    fun newId(): String
}

fun interface Clock {
    fun now(): Instant
}

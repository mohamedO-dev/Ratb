package com.ratb.domain.common

import java.time.Instant

fun interface IdGenerator {
    fun newId(): String
}

fun interface Clock {
    fun now(): Instant
}

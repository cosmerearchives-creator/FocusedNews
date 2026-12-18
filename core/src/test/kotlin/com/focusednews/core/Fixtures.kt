package com.focusednews.core

internal fun fixture(name: String): String =
    requireNotNull(object {}.javaClass.classLoader.getResource(name)) { "missing fixture $name" }.readText()

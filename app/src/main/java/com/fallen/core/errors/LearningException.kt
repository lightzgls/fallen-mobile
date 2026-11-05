package com.fallen.core.errors

class LearningException(val code: String, message: String = code) : Exception(message)

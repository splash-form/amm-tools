package org.splashform.adl14Converter

/** A message of the conversion of an archetype. */
class Adl14ConversionMessage(isError: Boolean, text: String) {

    val isError: Boolean = isError

    val text: String = text

    override fun toString(): String = (if (isError) "ERROR: " else "WARNING: ") + text
}

/** The messages of the conversion of an archetype, in order. */
class Adl14ConversionMessages {

    val messages: MutableList<Adl14ConversionMessage> = mutableListOf()

    val hasErrors: Boolean
        get() = messages.any { it -> it.isError }

    fun error(text: String) {
        messages.add(Adl14ConversionMessage(true, text))
    }

    fun warning(text: String) {
        messages.add(Adl14ConversionMessage(false, text))
    }
}

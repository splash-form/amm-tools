package org.splashform.ammModel.aom2.model.constraint

import org.splashform.ammModel.aom2.model.archetype.MultiplicityInterval

/**
 * Common defaults for archetype constraint classes. Returns fresh instances (rather than a
 * cached singleton, as in the Eiffel `once` original) since [MultiplicityInterval] is mutable
 * and callers may go on to adjust the bounds of what they're given.
 */
object CCommon {

    /** Default object occurrences, representing 1..1. */
    fun defaultOccurrences(): MultiplicityInterval = MultiplicityInterval.makeMandatory()

    /** Default property existence, representing 0..1. */
    fun defaultExistence(): MultiplicityInterval = MultiplicityInterval.makeOptional()
}

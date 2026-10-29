package org.splashform.archetypeCompiler

import org.splashform.bmmModel.metaModel.feature.BmmFunction
import org.splashform.bmmModel.metaModel.model.BmmModel

/**
 * The computed property (BMM function) [aPropName] of [aTypeName] in the flattened class, or null
 * if there is none. Archetypes may constrain computed properties (warning WCARMC): the Eiffel BMM
 * models these as properties marked `is_computed`, whereas here they are [BmmFunction]s, which
 * [BmmModel.hasProperty] doesn't report.
 */
fun BmmModel.computedPropertyDefinition(aTypeName: String, aPropName: String): BmmFunction? =
    if (hasTypeClassDefinition(aTypeName))
        typeClassDefinition(aTypeName).asFlat().features[aPropName] as? BmmFunction
    else
        null

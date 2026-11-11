package org.splashform.archetypeLibrary

/**
 * Descriptor of domain under which packages are defined. The top-level packages
 * provide the name space for archetypes, i.e. the 'EHR' in openEHR-EHR-CLUSTER.
 */
class ArchLibDomain(library: ArchetypeLibrary, domain: String) : ArchLibModelItem(library) {

    init {
        name = domain
        qualifiedName = domain
        groupName = GROUP_NAME
    }

    companion object {
        private const val GROUP_NAME = "domain"
    }
}

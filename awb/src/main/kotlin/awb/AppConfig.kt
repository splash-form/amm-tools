package org.splashform.awb

import org.splashform.grammarUtils.config.AppConfigFileReader
import java.io.File

/**
 * Application-wide access point for the config file: [init] is called exactly once
 * (from `App.main`) to load it, and every other accessor below delegates to the
 * underlying [AppConfigFileReader] so callers can write e.g. `AppConfig.getString(AUTHOR_NAME)`
 * directly rather than reaching through a `reader`/`cfg` property.
 */
object AppConfig {

    private lateinit var reader: AppConfigFileReader

    fun init(file: File) {
        cfgFilePath = file.absolutePath
        check(!::reader.isInitialized) { "AppConfig.init() called more than once" }
        reader = AppConfigFileReader.fromFile(file)
    }

    // Keep file path for use in error reporting
    var cfgFilePath: String = ""

    private fun requireReader(): AppConfigFileReader {
        check(::reader.isInitialized) { "AppConfig.init() must be called before use" }
        return reader
    }

    // ------------ Presence check ------------

    fun hasPath(path: String): Boolean = requireReader().hasPath(path)

    // ------------ String ------------

    fun getString(path: String): String = requireReader().getString(path)

    fun getStringOrNull(path: String): String? = requireReader().getStringOrNull(path)

    fun getStringOrDefault(path: String, default: String): String =
        requireReader().getStringOrDefault(path, default)

    // ------------ Boolean ------------

    fun getBoolean(path: String): Boolean = requireReader().getBoolean(path)

    fun getBooleanOrNull(path: String): Boolean? = requireReader().getBooleanOrNull(path)

    fun getBooleanOrDefault(path: String, default: Boolean): Boolean =
        requireReader().getBooleanOrDefault(path, default)

    // ------------ Int ------------

    fun getInt(path: String): Int = requireReader().getInt(path)

    fun getIntOrNull(path: String): Int? = requireReader().getIntOrNull(path)

    fun getIntOrDefault(path: String, default: Int): Int = requireReader().getIntOrDefault(path, default)

    // ------------ Arrays of primitives ------------

    fun getStringList(path: String): List<String> = requireReader().getStringList(path)

    /** The list of strings at [path], or [default] if there is nothing there. */
    fun getStringListOrDefault(path: String, default: List<String>): List<String> =
        if (requireReader().hasPath(path)) getStringList(path) else default

    fun getIntList(path: String): List<Int> = requireReader().getIntList(path)

    fun getBooleanList(path: String): List<Boolean> = requireReader().getBooleanList(path)

    // ------------ Maps of primitives ------------

    fun getStringMap(path: String): Map<String, String> = requireReader().getStringMap(path)

    fun getIntMap(path: String): Map<String, Int> = requireReader().getIntMap(path)

    fun getBooleanMap(path: String): Map<String, Boolean> = requireReader().getBooleanMap(path)

    // ------------ Scalar mutators ------------

    fun putString(path: String, value: String) = requireReader().putString(path, value)

    fun putBoolean(path: String, value: Boolean) = requireReader().putBoolean(path, value)

    fun putInt(path: String, value: Int) = requireReader().putInt(path, value)

    // ------------ Array mutators ------------

    fun putStringList(path: String, value: List<String>) = requireReader().putStringList(path, value)

    fun putIntList(path: String, value: List<Int>) = requireReader().putIntList(path, value)

    fun putBooleanList(path: String, value: List<Boolean>) = requireReader().putBooleanList(path, value)

    // ------------ Map mutators ------------

    fun putStringMap(path: String, value: Map<String, String>) = requireReader().putStringMap(path, value)

    fun putIntMap(path: String, value: Map<String, Int>) = requireReader().putIntMap(path, value)

    fun putBooleanMap(path: String, value: Map<String, Boolean>) = requireReader().putBooleanMap(path, value)

    // ------------ Removal ------------

    fun forgetPath(path: String) = requireReader().forgetPath(path)

    // ------------ Serialization ------------

    fun toJson(prettyPrint: Boolean = true): String = requireReader().toJson(prettyPrint)

    fun toFile(file: File, prettyPrint: Boolean = true) = requireReader().toFile(file, prettyPrint)

    // ------------ Well-known paths ------------

    const val COMPILER_VALIDATION_STRICT =  "/compiler/validation_strict"
    const val COMPILER_COMPILER_QUIET =     "/compiler/compiler_quiet"
    const val COMPILER_RM_FLATTENING =      "/compiler/rm_flattening"
    const val COMPILER_TYPE_MARKING =       "/compiler/type_marking"
    const val COMPILER_EXPORT_TPLS_AS_OPTS = "/compiler/export_tpls_as_opts"

    /**
     * Boolean: if true, generated outputs have ADL 2 coding, even from libraries whose `idCoding`
     * is `adl14` (as for the `--adl2-coding` option).
     */
    const val EXPORT_ADL2_CODING = "/export/adl2_coding"
    // knowledge graph (kg/): the form of the archetypes used: "differential" (default), "flat" or "opt"
    const val KG_FORM = "/kg/form"
    // IKM ontologies (kg/ikm-*.owl): whether they are written (default: no); the languages of the
    // terms and descriptions, e.g. ["en", "sv"] (default: the original language of each archetype);
    // and whether the OPTs have their definitions
    const val KG_IKM = "/kg/ikm"
    const val KG_IKM_LANGUAGES = "/kg/ikm_languages"
    const val KG_IKM_OPT_DEFINITIONS = "/kg/ikm_opt_definitions"

    const val FILE_SYSTEM_AOM_PROFILE_USER_DIRECTORY    = "/file_system/aom_profile_user_directory"
    const val FILE_SYSTEM_TERMINOLOGY_DIRECTORY         = "/file_system/terminology_directory"
    const val FILE_SYSTEM_EXPORT_DIRECTORY              = "/file_system/export_directory"
    const val FILE_SYSTEM_HTML_EXPORT_DIRECTORY         = "/file_system/html_export_directory"

    const val AUTHOR_NAME       = "/author_info/name"
    const val AUTHOR_ORG        = "/author_info/org"
    const val AUTHOR_COPYRIGHT  = "/author_info/copyright"
    const val AUTHOR_LICENCE    = "/author_info/licence"

    /**
     * No longer used: the reference models are those of the BMM config file (`bmmwb.cfg.json`,
     * see `BmmEnv.readConfig`); this entry of the awb config file, if any, is ignored.
     */
    const val REFERENCE_MODELS = "/reference_models"

    /**
     * Map<String, String>, e.g.:
     *
     * "locations": {
     *      "CKM": "/path/to/ckm/repo",
     * 		"abc": "/path/to/abd"
     * 	}
     */
    const val REPOSITORY_LOCATIONS = "/repository/locations"
    const val CURRENT_LIBRARY_NAME = "/repository/current_library_name"

    const val ARCHETYPE_VIEW_LANGUAGE = "/general/archetype_view_language"

    /**
     * Map<String, String>, e.g.:
     *
     * "namespaces": {
     *      "oe":     "org.openehr",
     * 		"snomed": "org.snomed"
     * 	}
     */
    const val NAMESPACES = "/general/namespaces"

    /**
     * Map<String, String>, e.g.:
     *
     * "url_templates": {
     *      "snomedct": "http://snomed.info/id/\$code_string",
     * 		"loinc":    "http://loinc.org/id/\$code_string",
     * 		"openehr":  "http://openehr.org/id/\$code_string"
     * 	}
     */
    const val TERMINOLOGY_URL_TEMPLATES = "/terminology/url_templates"
}

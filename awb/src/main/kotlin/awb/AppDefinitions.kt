package org.splashform.awb

import java.time.LocalDate

object AppDefinitions {

    const val AWB_CFG_FILENAME: String = "awb.cfg.json"

    // The URL to ADL Workbench's online help.
    const val ADL_HELP_PAGE_URL: String = "http://www.splashform.org/downloads"

    // The URL to ADL Workbench's problem reporter.
    const val BUG_REPORTER_URL: String = "https://github.com/splash_form"

    // URL for source project
    const val SOURCE_URL: String = "https://github.com/splash_form/xxx.git"

    // The path to ADL Workbench's release notes.
    const val RELEASE_NOTES_FILE_PATH: String = "http://www.splashform.org/awb/release_notes"

    // The URL to CKM.
    const val OPENEHR_CKM_URL: String = "http://www.openehr.org/ckm/"

    // URL of external tools help page in AWB documentation
    const val EXTERNAL_TOOLS_HELP_PAGE_URL: String = "http://www.splashform.org/help"

    const val DEFAULT_AUTHOR_NAME: String = "My Name <my_email@my_org.org>"

    const val DEFAULT_AUTHOR_ORG: String = "Org name <http://www.my_org.org>"

    val DEFAULT_AUTHOR_COPYRIGHT: String
        get() = "Copyright © " + LocalDate.now().year + " Name"

    const val DEFAULT_AUTHOR_LICENCE: String = "Creative Commons CC-BY 4.0 unported <http://creativecommons.org/>"

    // ----------------- resource paths -------------------

}
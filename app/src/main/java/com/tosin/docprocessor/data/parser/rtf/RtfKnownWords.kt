package com.tosin.docprocessor.data.parser.rtf

/**
 * Control words the parser recognises but does not model. Kept in one place so
 * the control-word dispatcher stays readable.
 */
internal object RtfKnownWords {

    /** Table cell merge control words → single WARNING, content preserved. */
    val MERGE_WORDS = setOf("clmgf", "clmrg", "clvmgf", "clvmrg")

    /** Notable constructs we recognise but do not model → INFO summary. */
    val WARN_WORDS = setOf(
        "shading", "cbpat", "outl", "nonshppict", "shpinst", "datastore",
        "xmlopen", "xmlclose", "themedata", "colorschememapping", "kerning",
        "trbrdrt", "trbrdrb", "trbrdrl", "trbrdrr", "clbrdrt", "clbrdrb",
        "clbrdrl", "clbrdrr", "clbrdrh", "clbrdrv", "cltxlrtb", "clftsWidth",
        "clwWidth", "clpadl", "clpadr", "clpadt", "clpadb", "clvertalt",
        "trpaddl", "trpaddd", "trpaddt", "trpaddb", "trcbpat", "trrh",
        "trpaddft", "trsp", "clcgp", "clshade", "clcf", "clcb"
    )
}

package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.theme.DocumentTheme

object DocxThemeSerializer {

    private fun attr(value: String): String = XmlTextSanitizer.escapeAttribute(value)

    fun serializeTheme(theme: DocumentTheme): String {
        val p = theme.palette
        fun cleanHex(c: String): String = c.removePrefix("#").uppercase()

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="${attr(theme.name)}">
  <a:themeElements>
    <a:clrScheme name="${attr(theme.name)}">
      <a:dk1><a:srgbClr val="${cleanHex(p.dark1)}"/></a:dk1>
      <a:lt1><a:srgbClr val="${cleanHex(p.light1)}"/></a:lt1>
      <a:dk2><a:srgbClr val="${cleanHex(p.dark2)}"/></a:dk2>
      <a:lt2><a:srgbClr val="${cleanHex(p.light2)}"/></a:lt2>
      <a:accent1><a:srgbClr val="${cleanHex(p.accent1)}"/></a:accent1>
      <a:accent2><a:srgbClr val="${cleanHex(p.accent2)}"/></a:accent2>
      <a:accent3><a:srgbClr val="${cleanHex(p.accent3)}"/></a:accent3>
      <a:accent4><a:srgbClr val="${cleanHex(p.accent4)}"/></a:accent4>
      <a:accent5><a:srgbClr val="${cleanHex(p.accent5)}"/></a:accent5>
      <a:accent6><a:srgbClr val="${cleanHex(p.accent6)}"/></a:accent6>
      <a:hlink><a:srgbClr val="${cleanHex(p.hyperlink)}"/></a:hlink>
      <a:folHlink><a:srgbClr val="${cleanHex(p.followedHyperlink)}"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="${attr(theme.name)}">
      <a:majorFont>
        <a:latin typeface="${attr(theme.majorFont)}"/>
        <a:ea typeface=""/>
        <a:cs typeface=""/>
      </a:majorFont>
      <a:minorFont>
        <a:latin typeface="${attr(theme.minorFont)}"/>
        <a:ea typeface=""/>
        <a:cs typeface=""/>
      </a:minorFont>
    </a:fontScheme>
    <a:fmtScheme name="${attr(theme.name)}">
      <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
      <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
      <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
      <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
    </a:fmtScheme>
  </a:themeElements>
</a:theme>""".trimIndent()
    }
}

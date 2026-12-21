package com.example.util

import com.example.model.AppLang

fun tr(lang: AppLang, id: String, en: String): String =
    if (lang == AppLang.EN) en else id

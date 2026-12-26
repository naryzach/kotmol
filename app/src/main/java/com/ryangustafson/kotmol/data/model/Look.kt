package com.ryangustafson.kotmol.data.model

/** How the structure is drawn, and what is left out. */
data class Look(
    val representation: Representation = Representation.BALL_AND_STICK,
    val colorScheme: ColorScheme = ColorScheme.CPK,
    val background: BackgroundTheme = BackgroundTheme.DARK_SLATE,
    val hideWaters: Boolean = false,
    val hideHydrogens: Boolean = false,
    val hideLigands: Boolean = false,
    val hideSideChains: Boolean = false,
    val highlightDisulfides: Boolean = true,
    val depthCueing: Boolean = true
)

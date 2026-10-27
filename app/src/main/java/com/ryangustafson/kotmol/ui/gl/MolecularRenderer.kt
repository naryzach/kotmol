package com.ryangustafson.kotmol.ui.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.BackgroundTheme
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Element
import com.ryangustafson.kotmol.data.model.LabelMode
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Representation
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ScreenLabel(
    val text: String,
    val subText: String? = null,
    val screenX: Float,
    val screenY: Float,
    val depth: Float,
    val color: Triple<Float, Float, Float>,
    val isKeySite: Boolean,
    val isCustom: Boolean = false,
    val customColorHex: Long = 0xFF38BDF8
)

data class FocusedHBond(
    val atomA: Atom,
    val atomB: Atom,
    val distance: Float,
    val screenX1: Float,
    val screenY1: Float,
    val screenX2: Float,
    val screenY2: Float,
    val midScreenX: Float,
    val midScreenY: Float
)

class MolecularRenderer : GLSurfaceView.Renderer {

    private var viewportWidth = 1080
    private var viewportHeight = 2400

    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)

    // Camera & Transform state
    var rotX = 15.0f
    var rotY = 25.0f
    var panX = 0.0f
    var panY = 0.0f
    var zoom = 1.0f

    var isAutoSpinning = false
    var depthCueing = true
    var backgroundTheme = BackgroundTheme.DARK_SLATE
        set(value) {
            field = value
            bgNeedsUpdate = true
        }

    var labelMode: LabelMode = LabelMode.NONE
    var customAnnotations: List<com.ryangustafson.kotmol.data.model.CustomAnnotation> = emptyList()
    var onLabelsUpdated: ((List<ScreenLabel>) -> Unit)? = null
    var onFocusedHBondsUpdated: ((List<FocusedHBond>) -> Unit)? = null
    var onAnimationStep: (() -> Unit)? = null
    var onAtomFocused: ((Atom?) -> Unit)? = null

    data class HBondPair(
        val atomA: Atom,
        val atomB: Atom,
        val distance: Float
    )
    val cachedFocusedHBondPairs = mutableListOf<HBondPair>()

    var focusedAtom: Atom? = null
        set(value) {
            if (field != value) {
                field = value
                updateFocusedHBondPairs()
                dataNeedsRebuild = true
            }
        }

    // Focus camera animation targets (smooth interpolation like OxideMol)
    private var animTargetPanX: Float? = null
    private var animTargetPanY: Float? = null
    private var animTargetZoom: Float? = null
    private var savedOverviewPanX: Float? = null
    private var savedOverviewPanY: Float? = null
    private var savedOverviewZoom: Float? = null

    private var bgNeedsUpdate = true
    private var maxHardwarePointSize = 1024.0f

    // Molecule and visualization settings
    private var currentMolecule: Molecule = Molecule.EMPTY
    private var representation: Representation = Representation.RIBBON
    private var colorScheme: ColorScheme = ColorScheme.SECONDARY_STRUCTURE
    private var filterWaters: Boolean = false
    private var filterHydrogens: Boolean = false
    private var filterLigands: Boolean = false
    private var filterSideChains: Boolean = false
    private var highlightDisulfides: Boolean = true

    // OpenGL Buffers - Atoms
    private var atomVertexBuffer: FloatBuffer? = null
    private var atomColorBuffer: FloatBuffer? = null
    private var atomRadiusBuffer: FloatBuffer? = null
    private var atomCount = 0

    // OpenGL Buffers - Bonds
    private var bondVertexBuffer: FloatBuffer? = null
    private var bondColorBuffer: FloatBuffer? = null
    private var bondVertexCount = 0

    // OpenGL Buffers - 3D Ribbon Mesh
    private var ribbonVertexBuffer: FloatBuffer? = null
    private var ribbonNormalBuffer: FloatBuffer? = null
    private var ribbonColorBuffer: FloatBuffer? = null
    private var ribbonVertexCount = 0

    // Shader Programs
    private var sphereProgram = 0
    private var lineProgram = 0
    private var ribbonProgram = 0

    // Sphere Shader Locations
    private var uSphereMvpLoc = 0
    private var uSphereMvLoc = 0
    private var uSphereProjLoc = 0
    private var uSphereViewportLoc = 0
    private var uSphereZoomLoc = 0
    private var uSphereMaxPointSizeLoc = 0
    private var uSphereFogEnabledLoc = 0
    private var uSphereFogNearLoc = 0
    private var uSphereFogFarLoc = 0
    private var uSphereBgColorLoc = 0
    private var aSpherePosLoc = 0
    private var aSphereColorLoc = 0
    private var aSphereRadiusLoc = 0

    // Line Shader Locations
    private var uLineMvpLoc = 0
    private var uLineMvLoc = 0
    private var uLineFogEnabledLoc = 0
    private var uLineFogNearLoc = 0
    private var uLineFogFarLoc = 0
    private var uLineBgColorLoc = 0
    private var aLinePosLoc = 0
    private var aLineColorLoc = 0

    // Ribbon Shader Locations
    private var uRibbonMvpLoc = 0
    private var uRibbonMvLoc = 0
    private var uRibbonFogEnabledLoc = 0
    private var uRibbonFogNearLoc = 0
    private var uRibbonFogFarLoc = 0
    private var uRibbonBgColorLoc = 0
    private var aRibbonPosLoc = 0
    private var aRibbonNormalLoc = 0
    private var aRibbonColorLoc = 0

    private var dataNeedsRebuild = false

    fun setMolecule(mol: Molecule) {
        if (currentMolecule.id != mol.id || currentMolecule.totalAtoms != mol.totalAtoms) {
            currentMolecule = mol
            updateFocusedHBondPairs()
            resetCamera()
            dataNeedsRebuild = true
        }
    }

    fun setRepresentation(rep: Representation) {
        if (representation != rep) {
            representation = rep
            dataNeedsRebuild = true
        }
    }

    fun setColorScheme(scheme: ColorScheme) {
        if (colorScheme != scheme) {
            colorScheme = scheme
            dataNeedsRebuild = true
        }
    }

    fun setFilterWaters(filter: Boolean) {
        if (filterWaters != filter) {
            filterWaters = filter
            updateFocusedHBondPairs()
            dataNeedsRebuild = true
        }
    }

    fun setFilterHydrogens(filter: Boolean) {
        if (filterHydrogens != filter) {
            filterHydrogens = filter
            dataNeedsRebuild = true
        }
    }

    fun setFilterLigands(filter: Boolean) {
        if (filterLigands != filter) {
            filterLigands = filter
            dataNeedsRebuild = true
        }
    }

    fun setFilterSideChains(filter: Boolean) {
        if (filterSideChains != filter) {
            filterSideChains = filter
            dataNeedsRebuild = true
        }
    }

    fun setHighlightDisulfides(highlight: Boolean) {
        if (highlightDisulfides != highlight) {
            highlightDisulfides = highlight
            dataNeedsRebuild = true
        }
    }

    fun resetCamera() {
        rotX = 15.0f
        rotY = 25.0f
        panX = 0.0f
        panY = 0.0f
        zoom = 1.0f
        animTargetPanX = null
        animTargetPanY = null
        animTargetZoom = null
        savedOverviewZoom = null
        focusedAtom = null
        onAtomFocused?.invoke(null)
    }

    fun pickAtom(tapX: Float, tapY: Float): Atom? {
        if (viewportWidth <= 0 || viewportHeight <= 0 || currentMolecule.atoms.isEmpty()) return null

        val inVec = FloatArray(4)
        val outVec = FloatArray(4)
        var closestAtom: Atom? = null
        var closestDistSq = 56f * 56f // 56px touch target
        var closestZ = Float.MAX_VALUE

        val atomsToTest = currentMolecule.atoms.filter {
            (!filterWaters || !it.isWater) &&
            (!filterHydrogens || (it.element != Element.HYDROGEN && it.element.symbol != "H")) &&
            (!filterLigands || !it.isHetero)
        }

        for (a in atomsToTest) {
            inVec[0] = a.x; inVec[1] = a.y; inVec[2] = a.z; inVec[3] = 1.0f
            Matrix.multiplyMV(outVec, 0, mvpMatrix, 0, inVec, 0)
            val w = outVec[3]
            if (w > 0.1f) {
                val ndcX = outVec[0] / w
                val ndcY = outVec[1] / w
                val ndcZ = outVec[2] / w
                if (ndcX in -1.1f..1.1f && ndcY in -1.1f..1.1f && ndcZ < 1.0f) {
                    val sx = (ndcX + 1.0f) * 0.5f * viewportWidth
                    val sy = (1.0f - ndcY) * 0.5f * viewportHeight
                    val dx = sx - tapX
                    val dy = sy - tapY
                    val distSq = dx * dx + dy * dy
                    if (distSq < closestDistSq || (distSq < closestDistSq * 1.5f && ndcZ < closestZ - 0.05f)) {
                        closestDistSq = distSq
                        closestZ = ndcZ
                        closestAtom = a
                    }
                }
            }
        }
        return closestAtom
    }

    fun focusOnAtom(atom: Atom) {
        if (savedOverviewZoom == null) {
            savedOverviewPanX = panX
            savedOverviewPanY = panY
            savedOverviewZoom = zoom
        }

        // Project atom through current rotation to find its position in view space
        val radX = Math.toRadians(rotX.toDouble())
        val radY = Math.toRadians(rotY.toDouble())
        val cosX = Math.cos(radX).toFloat(); val sinX = Math.sin(radX).toFloat()
        val cosY = Math.cos(radY).toFloat(); val sinY = Math.sin(radY).toFloat()

        // Rotate atom around Y then X (matching modelMatrix)
        val rx = cosY * atom.x + sinY * atom.z
        val ry = -sinX * sinY * atom.x + cosX * atom.y + sinX * cosY * atom.z

        val targetZoom = (zoom * 2.6f).coerceIn(2.6f, 6.5f)
        animTargetPanX = -rx * targetZoom
        animTargetPanY = -ry * targetZoom
        animTargetZoom = targetZoom
        focusedAtom = atom
        onAtomFocused?.invoke(atom)
        onAnimationStep?.invoke()
    }

    fun restoreOverview() {
        if (savedOverviewZoom != null) {
            animTargetPanX = savedOverviewPanX ?: 0f
            animTargetPanY = savedOverviewPanY ?: 0f
            animTargetZoom = savedOverviewZoom ?: 1f
            savedOverviewPanX = null
            savedOverviewPanY = null
            savedOverviewZoom = null
        }
        focusedAtom = null
        onAtomFocused?.invoke(null)
        onAnimationStep?.invoke()
    }

    fun stepAnimation(): Boolean {
        if (animTargetPanX != null && animTargetPanY != null && animTargetZoom != null) {
            val alpha = 0.24f
            panX += (animTargetPanX!! - panX) * alpha
            panY += (animTargetPanY!! - panY) * alpha
            zoom += (animTargetZoom!! - zoom) * alpha

            if (abs(animTargetPanX!! - panX) < 0.01f &&
                abs(animTargetPanY!! - panY) < 0.01f &&
                abs(animTargetZoom!! - zoom) < 0.01f
            ) {
                panX = animTargetPanX!!
                panY = animTargetPanY!!
                zoom = animTargetZoom!!
                animTargetPanX = null
                animTargetPanY = null
                animTargetZoom = null
                return false
            }
            return true
        }
        return false
    }

    /**
     * Exact 1:1 screen-to-world pixel mapping at the molecule's focal plane.
     * Perspective FOV is 45.0 degrees. 2 * tan(22.5 deg) = 0.82842712.
     */
    fun getWorldUnitsPerPixel(): Float {
        val cameraDistance = currentMolecule.maxExtent * 2.8f + 10.0f
        val visibleWorldHeight = cameraDistance * 0.82842712f
        return visibleWorldHeight / viewportHeight.coerceAtLeast(1)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        updateClearColor()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        // Query max point size from GPU hardware
        val pointSizeRange = FloatArray(2)
        GLES20.glGetFloatv(GLES20.GL_ALIASED_POINT_SIZE_RANGE, pointSizeRange, 0)
        maxHardwarePointSize = if (pointSizeRange[1] > 0f) pointSizeRange[1].coerceAtLeast(512.0f) else 1024.0f

        initShaders()
        dataNeedsRebuild = true
    }

    private fun updateClearColor() {
        GLES20.glClearColor(backgroundTheme.r, backgroundTheme.g, backgroundTheme.b, 1.0f)
        bgNeedsUpdate = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width
        viewportHeight = height
        GLES20.glViewport(0, 0, width, height)

        val aspect = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, 45.0f, aspect, 1.0f, 4000.0f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (bgNeedsUpdate) {
            updateClearColor()
        }

        if (dataNeedsRebuild) {
            rebuildBuffers()
            dataNeedsRebuild = false
        }

        if (isAutoSpinning) {
            rotY = (rotY + 0.45f) % 360f
        }

        val isCameraAnimating = stepAnimation()
        if (isCameraAnimating) {
            onAnimationStep?.invoke()
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (atomCount == 0 && bondVertexCount == 0 && ribbonVertexCount == 0) return

        // Camera stays at a safe distance outside the molecule bounding sphere
        val cameraDistance = currentMolecule.maxExtent * 2.8f + 10.0f
        Matrix.setLookAtM(
            viewMatrix, 0,
            0.0f, 0.0f, cameraDistance,
            0.0f, 0.0f, 0.0f,
            0.0f, 1.0f, 0.0f
        )

        // Model Matrix: Pan -> Rotate -> Scale (around center)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, panX, panY, 0.0f)
        Matrix.rotateM(modelMatrix, 0, rotX, 1.0f, 0.0f, 0.0f)
        Matrix.rotateM(modelMatrix, 0, rotY, 0.0f, 1.0f, 0.0f)
        Matrix.scaleM(modelMatrix, 0, zoom, zoom, zoom)

        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvMatrix, 0)

        val fogNear = (cameraDistance - currentMolecule.maxExtent * zoom * 0.7f).coerceAtLeast(1.0f)
        val fogFar = (cameraDistance + currentMolecule.maxExtent * zoom * 1.5f).coerceAtLeast(fogNear + 5.0f)
        val fogEnabledVal = if (depthCueing) 1.0f else 0.0f

        // 1. Draw 3D Smooth Continuous Ribbon
        if (representation == Representation.RIBBON && ribbonVertexCount > 0) {
            GLES20.glUseProgram(ribbonProgram)
            GLES20.glUniformMatrix4fv(uRibbonMvpLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uRibbonMvLoc, 1, false, mvMatrix, 0)
            GLES20.glUniform1f(uRibbonFogEnabledLoc, fogEnabledVal)
            GLES20.glUniform1f(uRibbonFogNearLoc, fogNear)
            GLES20.glUniform1f(uRibbonFogFarLoc, fogFar)
            GLES20.glUniform3f(uRibbonBgColorLoc, backgroundTheme.r, backgroundTheme.g, backgroundTheme.b)

            ribbonVertexBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aRibbonPosLoc)
            GLES20.glVertexAttribPointer(aRibbonPosLoc, 3, GLES20.GL_FLOAT, false, 0, ribbonVertexBuffer)

            ribbonNormalBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aRibbonNormalLoc)
            GLES20.glVertexAttribPointer(aRibbonNormalLoc, 3, GLES20.GL_FLOAT, false, 0, ribbonNormalBuffer)

            ribbonColorBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aRibbonColorLoc)
            GLES20.glVertexAttribPointer(aRibbonColorLoc, 4, GLES20.GL_FLOAT, false, 0, ribbonColorBuffer)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, ribbonVertexCount)

            GLES20.glDisableVertexAttribArray(aRibbonPosLoc)
            GLES20.glDisableVertexAttribArray(aRibbonNormalLoc)
            GLES20.glDisableVertexAttribArray(aRibbonColorLoc)
        }

        // 2. Draw Bonds (Lines)
        if (bondVertexCount > 0 && representation != Representation.SPACEFILL) {
            GLES20.glUseProgram(lineProgram)
            GLES20.glUniformMatrix4fv(uLineMvpLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uLineMvLoc, 1, false, mvMatrix, 0)
            GLES20.glUniform1f(uLineFogEnabledLoc, fogEnabledVal)
            GLES20.glUniform1f(uLineFogNearLoc, fogNear)
            GLES20.glUniform1f(uLineFogFarLoc, fogFar)
            GLES20.glUniform3f(uLineBgColorLoc, backgroundTheme.r, backgroundTheme.g, backgroundTheme.b)

            bondVertexBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aLinePosLoc)
            GLES20.glVertexAttribPointer(aLinePosLoc, 3, GLES20.GL_FLOAT, false, 0, bondVertexBuffer)

            bondColorBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aLineColorLoc)
            GLES20.glVertexAttribPointer(aLineColorLoc, 4, GLES20.GL_FLOAT, false, 0, bondColorBuffer)

            val lineWidth = when (representation) {
                Representation.STICKS -> (5.5f * zoom).coerceIn(1.2f, 22.0f)
                Representation.BACKBONE -> (4.5f * zoom).coerceIn(1.0f, 18.0f)
                Representation.WIREFRAME -> 2.2f
                Representation.RIBBON -> (3.5f * zoom).coerceIn(1.0f, 14.0f)
                else -> (3.2f * zoom).coerceIn(0.6f, 14.0f)
            }
            GLES20.glLineWidth(lineWidth)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, bondVertexCount)

            GLES20.glDisableVertexAttribArray(aLinePosLoc)
            GLES20.glDisableVertexAttribArray(aLineColorLoc)
        }

        // 3. Draw Atoms (Lit Spheres) - skipped in WIREFRAME and RIBBON
        if (atomCount > 0 && representation != Representation.WIREFRAME && representation != Representation.RIBBON) {
            GLES20.glUseProgram(sphereProgram)
            GLES20.glUniformMatrix4fv(uSphereMvpLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uSphereMvLoc, 1, false, mvMatrix, 0)
            GLES20.glUniformMatrix4fv(uSphereProjLoc, 1, false, projectionMatrix, 0)
            GLES20.glUniform2f(uSphereViewportLoc, viewportWidth.toFloat(), viewportHeight.toFloat())
            GLES20.glUniform1f(uSphereZoomLoc, zoom)
            GLES20.glUniform1f(uSphereMaxPointSizeLoc, maxHardwarePointSize)
            GLES20.glUniform1f(uSphereFogEnabledLoc, fogEnabledVal)
            GLES20.glUniform1f(uSphereFogNearLoc, fogNear)
            GLES20.glUniform1f(uSphereFogFarLoc, fogFar)
            GLES20.glUniform3f(uSphereBgColorLoc, backgroundTheme.r, backgroundTheme.g, backgroundTheme.b)

            atomVertexBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aSpherePosLoc)
            GLES20.glVertexAttribPointer(aSpherePosLoc, 3, GLES20.GL_FLOAT, false, 0, atomVertexBuffer)

            atomColorBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aSphereColorLoc)
            GLES20.glVertexAttribPointer(aSphereColorLoc, 4, GLES20.GL_FLOAT, false, 0, atomColorBuffer)

            atomRadiusBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aSphereRadiusLoc)
            GLES20.glVertexAttribPointer(aSphereRadiusLoc, 1, GLES20.GL_FLOAT, false, 0, atomRadiusBuffer)

            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, atomCount)

            GLES20.glDisableVertexAttribArray(aSpherePosLoc)
            GLES20.glDisableVertexAttribArray(aSphereColorLoc)
            GLES20.glDisableVertexAttribArray(aSphereRadiusLoc)
        }

        // 4. Update Projected 3D Labels & Hydrogen Bonds
        updateScreenLabels()
        updateFocusedHBonds()
    }

    fun updateFocusedHBondPairs() {
        cachedFocusedHBondPairs.clear()
        val focus = focusedAtom ?: return
        val rawAtoms = currentMolecule.atoms
        if (rawAtoms.isEmpty()) return

        val polarSymbols = setOf("N", "O", "S", "F")
        // Focused residue polar atoms
        val focusPolarAtoms = rawAtoms.filter {
            it.chainId == focus.chainId && it.resSeq == focus.resSeq &&
            (!filterWaters || !it.isWater) && it.element.symbol in polarSymbols
        }
        if (focusPolarAtoms.isEmpty()) return

        val candidatePolarAtoms = rawAtoms.filter {
            (!filterWaters || !it.isWater) && it.element.symbol in polarSymbols &&
            !(it.chainId == focus.chainId && it.resSeq == focus.resSeq)
        }

        val seen = mutableSetOf<Pair<Int, Int>>()
        for (a in focusPolarAtoms) {
            for (b in candidatePolarAtoms) {
                // If both are backbone in the same chain, require at least 2 residue separation
                if (a.chainId == b.chainId && a.isBackbone && b.isBackbone) {
                    if (kotlin.math.abs(a.resSeq - b.resSeq) < 2) continue
                }
                val dx = a.x - b.x
                val dy = a.y - b.y
                val dz = a.z - b.z
                val distSq = dx * dx + dy * dy + dz * dz
                // OxideMol hydrogen bond distance range: 2.1 to 3.6 Å
                if (distSq in (2.1f * 2.1f)..(3.6f * 3.6f)) {
                    val pairKey = if (a.serial < b.serial) (a.serial to b.serial) else (b.serial to a.serial)
                    if (seen.add(pairKey)) {
                        cachedFocusedHBondPairs.add(HBondPair(a, b, kotlin.math.sqrt(distSq)))
                    }
                }
            }
        }
        cachedFocusedHBondPairs.sortBy { it.distance }
    }

    private fun updateFocusedHBonds() {
        if (viewportWidth <= 0 || viewportHeight <= 0 || cachedFocusedHBondPairs.isEmpty()) {
            onFocusedHBondsUpdated?.invoke(emptyList())
            return
        }

        val inVecA = FloatArray(4)
        val outVecA = FloatArray(4)
        val inVecB = FloatArray(4)
        val outVecB = FloatArray(4)
        val projectedBonds = mutableListOf<FocusedHBond>()

        for (pair in cachedFocusedHBondPairs) {
            val a = pair.atomA
            val b = pair.atomB

            inVecA[0] = a.x; inVecA[1] = a.y; inVecA[2] = a.z; inVecA[3] = 1.0f
            Matrix.multiplyMV(outVecA, 0, mvpMatrix, 0, inVecA, 0)

            inVecB[0] = b.x; inVecB[1] = b.y; inVecB[2] = b.z; inVecB[3] = 1.0f
            Matrix.multiplyMV(outVecB, 0, mvpMatrix, 0, inVecB, 0)

            val wA = outVecA[3]
            val wB = outVecB[3]

            if (wA > 0.1f && wB > 0.1f) {
                val ndcXA = outVecA[0] / wA
                val ndcYA = outVecA[1] / wA
                val ndcXB = outVecB[0] / wB
                val ndcYB = outVecB[1] / wB

                if ((ndcXA in -1.5f..1.5f && ndcYA in -1.5f..1.5f) ||
                    (ndcXB in -1.5f..1.5f && ndcYB in -1.5f..1.5f)) {
                    val sXA = (ndcXA + 1.0f) * 0.5f * viewportWidth
                    val sYA = (1.0f - ndcYA) * 0.5f * viewportHeight
                    val sXB = (ndcXB + 1.0f) * 0.5f * viewportWidth
                    val sYB = (1.0f - ndcYB) * 0.5f * viewportHeight

                    val midX = (sXA + sXB) * 0.5f
                    val midY = (sYA + sYB) * 0.5f

                    projectedBonds.add(
                        FocusedHBond(
                            atomA = a,
                            atomB = b,
                            distance = pair.distance,
                            screenX1 = sXA,
                            screenY1 = sYA,
                            screenX2 = sXB,
                            screenY2 = sYB,
                            midScreenX = midX,
                            midScreenY = midY
                        )
                    )
                }
            }
        }

        onFocusedHBondsUpdated?.invoke(projectedBonds)
    }

    private fun updateScreenLabels() {
        if (viewportWidth <= 0 || viewportHeight <= 0) {
            onLabelsUpdated?.invoke(emptyList())
            return
        }

        if (labelMode == LabelMode.NONE && customAnnotations.isEmpty()) {
            onLabelsUpdated?.invoke(emptyList())
            return
        }

        val inVec = FloatArray(4)
        val outVec = FloatArray(4)
        val labels = mutableListOf<ScreenLabel>()

        if (labelMode != LabelMode.NONE) {
            val candidates: List<Atom> = when (labelMode) {
                LabelMode.NONE -> emptyList()
                LabelMode.KEY_SITES -> {
                    val cysSeqs = currentMolecule.disulfideBonds.flatMap { listOf(it.cys1Seq, it.cys2Seq) }.toSet()
                    currentMolecule.atoms.filter { it.isAlphaCarbon && it.resSeq in cysSeqs }
                }
                LabelMode.EVERY_5 -> {
                    currentMolecule.atoms.filter { it.isAlphaCarbon && (it.resSeq % 5 == 0 || it.resSeq == 1) }
                }
                LabelMode.ALL_RESIDUES -> {
                    currentMolecule.atoms.filter { it.isAlphaCarbon }
                }
                LabelMode.LIGANDS -> {
                    currentMolecule.atoms.filter { it.isHetero && !it.isWater }
                }
            }

            for (a in candidates) {
                inVec[0] = a.x; inVec[1] = a.y; inVec[2] = a.z; inVec[3] = 1.0f
                Matrix.multiplyMV(outVec, 0, mvpMatrix, 0, inVec, 0)
                val w = outVec[3]
                if (w > 0.1f) {
                    val ndcX = outVec[0] / w
                    val ndcY = outVec[1] / w
                    val ndcZ = outVec[2] / w
                    if (ndcX in -1.15f..1.15f && ndcY in -1.15f..1.15f && ndcZ < 1.0f) {
                        val sx = (ndcX + 1.0f) * 0.5f * viewportWidth
                        val sy = (1.0f - ndcY) * 0.5f * viewportHeight
                        val text = when (labelMode) {
                            LabelMode.LIGANDS -> "${a.resName} ${a.name}"
                            else -> "${a.resName} ${a.resSeq}"
                        }
                        labels.add(
                            ScreenLabel(
                                text = text,
                                screenX = sx,
                                screenY = sy,
                                depth = ndcZ,
                                color = calculateAtomColor(a),
                                isKeySite = a.resName.equals("CYS", ignoreCase = true)
                            )
                        )
                    }
                }
            }
        }

        // Project Custom Annotations (pinned to 3D model)
        for (anno in customAnnotations) {
            val target = currentMolecule.atoms.firstOrNull { it.resSeq == anno.resSeq && it.isAlphaCarbon }
                ?: currentMolecule.atoms.firstOrNull { it.resSeq == anno.resSeq }
            if (target != null) {
                inVec[0] = target.x; inVec[1] = target.y; inVec[2] = target.z; inVec[3] = 1.0f
                Matrix.multiplyMV(outVec, 0, mvpMatrix, 0, inVec, 0)
                val w = outVec[3]
                if (w > 0.1f) {
                    val ndcX = outVec[0] / w
                    val ndcY = outVec[1] / w
                    val ndcZ = outVec[2] / w
                    if (ndcX in -1.15f..1.15f && ndcY in -1.15f..1.15f && ndcZ < 1.0f) {
                        val sx = (ndcX + 1.0f) * 0.5f * viewportWidth
                        val sy = (1.0f - ndcY) * 0.5f * viewportHeight
                        labels.add(
                            ScreenLabel(
                                text = anno.text,
                                subText = "${target.resName} ${target.resSeq}",
                                screenX = sx,
                                screenY = sy,
                                depth = ndcZ,
                                color = Triple(1f, 1f, 1f),
                                isKeySite = false,
                                isCustom = true,
                                customColorHex = anno.colorHex
                            )
                        )
                    }
                }
            }
        }

        onLabelsUpdated?.invoke(labels)
    }

    private fun rebuildBuffers() {
        val rawAtoms = currentMolecule.atoms
        if (rawAtoms.isEmpty()) {
            atomCount = 0
            bondVertexCount = 0
            ribbonVertexCount = 0
            return
        }

        // Identify local interaction pocket (focused residue + H-bond partner atoms)
        val focus = focusedAtom
        val focusPocketIndices = mutableSetOf<Int>()
        if (focus != null) {
            val focusSeq = focus.resSeq
            val focusChain = focus.chainId
            for (i in rawAtoms.indices) {
                val a = rawAtoms[i]
                if (a.chainId == focusChain && a.resSeq == focusSeq && (!filterWaters || !a.isWater)) {
                    focusPocketIndices.add(i)
                }
            }
            for (pair in cachedFocusedHBondPairs) {
                val idxA = rawAtoms.indexOfFirst { it.serial == pair.atomA.serial }
                val idxB = rawAtoms.indexOfFirst { it.serial == pair.atomB.serial }
                if (idxA != -1) focusPocketIndices.add(idxA)
                if (idxB != -1) focusPocketIndices.add(idxB)
            }
        }

        val visibleAtoms = mutableListOf<Atom>()
        val indexRemap = IntArray(rawAtoms.size) { -1 }

        for (i in rawAtoms.indices) {
            val a = rawAtoms[i]
            val inPocket = i in focusPocketIndices
            if (!inPocket) {
                if (filterWaters && a.isWater) continue
                if (filterHydrogens && (a.element == Element.HYDROGEN || a.element.symbol == "H")) continue
                if (filterLigands && a.isHetero && !a.isWater) continue
                if (filterSideChains && a.isSideChain) continue
                if (representation == Representation.BACKBONE && !a.isAlphaCarbon) continue
            }

            indexRemap[i] = visibleAtoms.size
            visibleAtoms.add(a)
        }

        // Determine which atoms should render as 3D spheres
        val sphereIndices: List<Int> = if (representation == Representation.RIBBON) {
            // In Ribbon mode, reveal the local interaction pocket in crisp Ball & Stick
            focusPocketIndices.filter { indexRemap[it] != -1 }
        } else if (representation == Representation.WIREFRAME) {
            emptyList()
        } else {
            visibleAtoms.indices.toList()
        }

        atomCount = sphereIndices.size

        if (sphereIndices.isNotEmpty()) {
            val posBytes = ByteBuffer.allocateDirect(sphereIndices.size * 3 * 4).order(ByteOrder.nativeOrder())
            val colBytes = ByteBuffer.allocateDirect(sphereIndices.size * 4 * 4).order(ByteOrder.nativeOrder())
            val radBytes = ByteBuffer.allocateDirect(sphereIndices.size * 1 * 4).order(ByteOrder.nativeOrder())

            val posBuf = posBytes.asFloatBuffer()
            val colBuf = colBytes.asFloatBuffer()
            val radBuf = radBytes.asFloatBuffer()

            val scale = when (representation) {
                Representation.BALL_AND_STICK -> 0.35f
                Representation.SPACEFILL -> 0.95f
                Representation.STICKS -> 0.18f
                Representation.BACKBONE -> 0.45f
                Representation.RIBBON -> 0.32f
                else -> 0.35f
            }

            for (idx in sphereIndices) {
                val a = if (representation == Representation.RIBBON) rawAtoms[idx] else visibleAtoms[idx]
                posBuf.put(a.x)
                posBuf.put(a.y)
                posBuf.put(a.z)

                val (r, g, b) = calculateAtomColor(a)
                colBuf.put(r)
                colBuf.put(g)
                colBuf.put(b)
                colBuf.put(1.0f)

                radBuf.put(a.element.vdwRadius * scale)
            }

            posBuf.position(0)
            colBuf.position(0)
            radBuf.position(0)

            atomVertexBuffer = posBuf
            atomColorBuffer = colBuf
            atomRadiusBuffer = radBuf
        } else {
            atomVertexBuffer = null
            atomColorBuffer = null
            atomRadiusBuffer = null
        }

        // Build 3D Ribbon Mesh
        if (representation == Representation.RIBBON) {
            buildRibbonMesh(visibleAtoms)
        } else {
            ribbonVertexBuffer = null
            ribbonNormalBuffer = null
            ribbonColorBuffer = null
            ribbonVertexCount = 0
        }

        // Build Bonds
        val visibleBonds = mutableListOf<Pair<Int, Int>>()
        if (representation == Representation.BACKBONE) {
            for (i in 0 until visibleAtoms.size - 1) {
                val a1 = visibleAtoms[i]
                val a2 = visibleAtoms[i + 1]
                if (a1.chainId == a2.chainId && a2.resSeq == a1.resSeq + 1) {
                    val dx = a1.x - a2.x
                    val dy = a1.y - a2.y
                    val dz = a1.z - a2.z
                    val dist = dx * dx + dy * dy + dz * dz
                    if (dist < 25.0f) {
                        visibleBonds.add(i to (i + 1))
                    }
                }
            }
        } else if (representation == Representation.RIBBON) {
            // Focus pocket bonds
            if (focusPocketIndices.isNotEmpty()) {
                for (bond in currentMolecule.bonds) {
                    if (bond.atom1Index in focusPocketIndices && bond.atom2Index in focusPocketIndices) {
                        val i1 = indexRemap[bond.atom1Index]
                        val i2 = indexRemap[bond.atom2Index]
                        if (i1 != -1 && i2 != -1) {
                            visibleBonds.add(i1 to i2)
                        }
                    }
                }
            }
            if (!filterSideChains) {
                for (bond in currentMolecule.bonds) {
                    val a1 = rawAtoms[bond.atom1Index]
                    val a2 = rawAtoms[bond.atom2Index]
                    if (a1.isSideChain || a2.isSideChain) {
                        val i1 = indexRemap[bond.atom1Index]
                        val i2 = indexRemap[bond.atom2Index]
                        if (i1 != -1 && i2 != -1 && (i1 to i2) !in visibleBonds) {
                            visibleBonds.add(i1 to i2)
                        }
                    }
                }
            }
        } else {
            for (bond in currentMolecule.bonds) {
                val i1 = indexRemap[bond.atom1Index]
                val i2 = indexRemap[bond.atom2Index]
                if (i1 != -1 && i2 != -1) {
                    visibleBonds.add(i1 to i2)
                }
            }
        }

        // Disulfide bonds highlighting
        val disulfidePairs = mutableListOf<Pair<Int, Int>>()
        if (highlightDisulfides) {
            val cysSg = visibleAtoms.mapIndexedNotNull { idx, a ->
                if (a.resName.equals("CYS", ignoreCase = true) && a.name == "SG") idx to a else null
            }
            for (i in 0 until cysSg.size) {
                for (j in i + 1 until cysSg.size) {
                    val (idx1, a1) = cysSg[i]
                    val (idx2, a2) = cysSg[j]
                    val dx = a1.x - a2.x
                    val dy = a1.y - a2.y
                    val dz = a1.z - a2.z
                    val dist = sqrt(dx * dx + dy * dy + dz * dz)
                    if (dist in 1.8f..2.5f) {
                        disulfidePairs.add(idx1 to idx2)
                    }
                }
            }
        }

        val totalBonds = visibleBonds.size + disulfidePairs.size
        bondVertexCount = totalBonds * 4
        if (bondVertexCount > 0) {
            val bPosBytes = ByteBuffer.allocateDirect(bondVertexCount * 3 * 4).order(ByteOrder.nativeOrder())
            val bColBytes = ByteBuffer.allocateDirect(bondVertexCount * 4 * 4).order(ByteOrder.nativeOrder())
            val bPosBuf = bPosBytes.asFloatBuffer()
            val bColBuf = bColBytes.asFloatBuffer()

            // Regular bonds
            for ((i1, i2) in visibleBonds) {
                val a1 = visibleAtoms[i1]
                val a2 = visibleAtoms[i2]
                val midX = (a1.x + a2.x) * 0.5f
                val midY = (a1.y + a2.y) * 0.5f
                val midZ = (a1.z + a2.z) * 0.5f

                val (r1, g1, b1) = calculateAtomColor(a1)
                val (r2, g2, b2) = calculateAtomColor(a2)

                bPosBuf.put(a1.x); bPosBuf.put(a1.y); bPosBuf.put(a1.z)
                bColBuf.put(r1); bColBuf.put(g1); bColBuf.put(b1); bColBuf.put(1.0f)

                bPosBuf.put(midX); bPosBuf.put(midY); bPosBuf.put(midZ)
                bColBuf.put(r1); bColBuf.put(g1); bColBuf.put(b1); bColBuf.put(1.0f)

                bPosBuf.put(midX); bPosBuf.put(midY); bPosBuf.put(midZ)
                bColBuf.put(r2); bColBuf.put(g2); bColBuf.put(b2); bColBuf.put(1.0f)

                bPosBuf.put(a2.x); bPosBuf.put(a2.y); bPosBuf.put(a2.z)
                bColBuf.put(r2); bColBuf.put(g2); bColBuf.put(b2); bColBuf.put(1.0f)
            }

            // Disulfide bridge highlighted lines (Bright Gold/Yellow)
            for ((i1, i2) in disulfidePairs) {
                val a1 = visibleAtoms[i1]
                val a2 = visibleAtoms[i2]
                val midX = (a1.x + a2.x) * 0.5f
                val midY = (a1.y + a2.y) * 0.5f
                val midZ = (a1.z + a2.z) * 0.5f

                val goldR = 0.98f; val goldG = 0.82f; val goldB = 0.12f

                bPosBuf.put(a1.x); bPosBuf.put(a1.y); bPosBuf.put(a1.z)
                bColBuf.put(goldR); bColBuf.put(goldG); bColBuf.put(goldB); bColBuf.put(1.0f)

                bPosBuf.put(midX); bPosBuf.put(midY); bPosBuf.put(midZ)
                bColBuf.put(goldR); bColBuf.put(goldG); bColBuf.put(goldB); bColBuf.put(1.0f)

                bPosBuf.put(midX); bPosBuf.put(midY); bPosBuf.put(midZ)
                bColBuf.put(goldR); bColBuf.put(goldG); bColBuf.put(goldB); bColBuf.put(1.0f)

                bPosBuf.put(a2.x); bPosBuf.put(a2.y); bPosBuf.put(a2.z)
                bColBuf.put(goldR); bColBuf.put(goldG); bColBuf.put(goldB); bColBuf.put(1.0f)
            }

            bondVertexBuffer = bPosBuf
            bondColorBuffer = bColBuf
        } else {
            bondVertexBuffer = null
            bondColorBuffer = null
        }
    }

    /**
     * Builds a continuous 3D Ribbon model with Rotation-Minimizing Parallel Transport Frame (RMF).
     * Eliminates segmented twisting and sudden normal flips.
     */
    private fun buildRibbonMesh(visibleAtoms: List<Atom>) {
        val caAtoms = visibleAtoms.filter { it.isAlphaCarbon }
        if (caAtoms.size < 2) {
            ribbonVertexCount = 0
            return
        }

        val chainGroups = caAtoms.groupBy { it.chainId }
        val triangleVerts = mutableListOf<Float>()
        val triangleNorms = mutableListOf<Float>()
        val triangleCols = mutableListOf<Float>()

        for ((_, chainAtoms) in chainGroups) {
            if (chainAtoms.size < 2) continue

            // Split into continuous peptide chains
            val segments = mutableListOf<List<Atom>>()
            var currentSeg = mutableListOf(chainAtoms[0])

            for (k in 1 until chainAtoms.size) {
                val prev = chainAtoms[k - 1]
                val curr = chainAtoms[k]
                val dx = curr.x - prev.x
                val dy = curr.y - prev.y
                val dz = curr.z - prev.z
                val distSq = dx * dx + dy * dy + dz * dz
                if (curr.resSeq - prev.resSeq in 1..2 && distSq < 25.0f) {
                    currentSeg.add(curr)
                } else {
                    if (currentSeg.size >= 2) segments.add(currentSeg)
                    currentSeg = mutableListOf(curr)
                }
            }
            if (currentSeg.size >= 2) segments.add(currentSeg)

            for (seg in segments) {
                val n = seg.size
                val stepsPerResidue = 5

                // 1. Generate full smooth spine points & tangents along the chain
                val spinePoints = mutableListOf<FloatArray>()
                val spineAtoms = mutableListOf<Atom>()

                for (i in 0 until n - 1) {
                    val p0 = seg[max(0, i - 1)]
                    val p1 = seg[i]
                    val p2 = seg[i + 1]
                    val p3 = seg[min(n - 1, i + 2)]

                    val count = if (i == n - 2) stepsPerResidue else stepsPerResidue - 1
                    for (s in 0..count) {
                        val t = s.toFloat() / stepsPerResidue
                        val qx = catmullRom(p0.x, p1.x, p2.x, p3.x, t)
                        val qy = catmullRom(p0.y, p1.y, p2.y, p3.y, t)
                        val qz = catmullRom(p0.z, p1.z, p2.z, p3.z, t)
                        spinePoints.add(floatArrayOf(qx, qy, qz))
                        spineAtoms.add(if (t < 0.5f) p1 else p2)
                    }
                }

                val numPoints = spinePoints.size
                if (numPoints < 2) continue

                // 2. Compute smooth tangents along the spine
                val tangents = Array(numPoints) { FloatArray(3) }
                for (k in 0 until numPoints) {
                    val prev = spinePoints[max(0, k - 1)]
                    val next = spinePoints[min(numPoints - 1, k + 1)]
                    val tx = next[0] - prev[0]
                    val ty = next[1] - prev[1]
                    val tz = next[2] - prev[2]
                    val len = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.0001f)
                    tangents[k] = floatArrayOf(tx / len, ty / len, tz / len)
                }

                // 3. Rotation-Minimizing Parallel Transport Frame (Bishop Frame)
                val normals = Array(numPoints) { FloatArray(3) }
                val binormals = Array(numPoints) { FloatArray(3) }

                // Initial frame at k = 0
                val t0 = tangents[0]
                val initUp = if (abs(t0[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
                var bx = t0[1] * initUp[2] - t0[2] * initUp[1]
                var by = t0[2] * initUp[0] - t0[0] * initUp[2]
                var bz = t0[0] * initUp[1] - t0[1] * initUp[0]
                val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(0.0001f)
                binormals[0] = floatArrayOf(bx / bLen, by / bLen, bz / bLen)
                normals[0] = cross(binormals[0], t0)

                // Propagate along the spine using double reflection
                for (k in 1 until numPoints) {
                    val pPrev = spinePoints[k - 1]
                    val pCurr = spinePoints[k]
                    val v1x = pCurr[0] - pPrev[0]
                    val v1y = pCurr[1] - pPrev[1]
                    val v1z = pCurr[2] - pPrev[2]
                    val c1 = v1x * v1x + v1y * v1y + v1z * v1z

                    if (c1 > 1e-8f) {
                        val nPrev = normals[k - 1]
                        val tPrev = tangents[k - 1]
                        val dot1N = 2.0f * (v1x * nPrev[0] + v1y * nPrev[1] + v1z * nPrev[2]) / c1
                        val rLx = nPrev[0] - dot1N * v1x
                        val rLy = nPrev[1] - dot1N * v1y
                        val rLz = nPrev[2] - dot1N * v1z

                        val dot1T = 2.0f * (v1x * tPrev[0] + v1y * tPrev[1] + v1z * tPrev[2]) / c1
                        val tLx = tPrev[0] - dot1T * v1x
                        val tLy = tPrev[1] - dot1T * v1y
                        val tLz = tPrev[2] - dot1T * v1z

                        val tCurr = tangents[k]
                        val v2x = tCurr[0] - tLx
                        val v2y = tCurr[1] - tLy
                        val v2z = tCurr[2] - tLz
                        val c2 = v2x * v2x + v2y * v2y + v2z * v2z

                        if (c2 > 1e-8f) {
                            val dot2 = 2.0f * (v2x * rLx + v2y * rLy + v2z * rLz) / c2
                            val nx = rLx - dot2 * v2x
                            val ny = rLy - dot2 * v2y
                            val nz = rLz - dot2 * v2z
                            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                            normals[k] = floatArrayOf(nx / nLen, ny / nLen, nz / nLen)
                        } else {
                            normals[k] = normals[k - 1]
                        }
                    } else {
                        normals[k] = normals[k - 1]
                    }
                    binormals[k] = cross(tangents[k], normals[k])
                }

                // 4. Construct solid continuous 3D ribbon geometry
                for (k in 0 until numPoints - 1) {
                    val q1 = spinePoints[k]
                    val q2 = spinePoints[k + 1]
                    val b1 = binormals[k]
                    val b2 = binormals[k + 1]
                    val n1 = normals[k]
                    val n2 = normals[k + 1]
                    val a1 = spineAtoms[k]
                    val a2 = spineAtoms[k + 1]

                    val w1 = if (a1.isHelix) 1.35f else if (a1.isSheet) 1.25f else 0.32f
                    val w2 = if (a2.isHelix) 1.35f else if (a2.isSheet) 1.25f else 0.32f
                    val h1 = if (a1.isHelix) 0.14f else if (a1.isSheet) 0.12f else 0.12f
                    val h2 = if (a2.isHelix) 0.14f else if (a2.isSheet) 0.12f else 0.12f

                    val hw1 = w1 * 0.5f; val hh1 = h1 * 0.5f
                    val hw2 = w2 * 0.5f; val hh2 = h2 * 0.5f

                    val col1 = calculateAtomColor(a1)
                    val col2 = calculateAtomColor(a2)

                    // Quad 1: Top Ribbon Face
                    val topL1 = floatArrayOf(q1[0] - b1[0] * hw1 + n1[0] * hh1, q1[1] - b1[1] * hw1 + n1[1] * hh1, q1[2] - b1[2] * hw1 + n1[2] * hh1)
                    val topR1 = floatArrayOf(q1[0] + b1[0] * hw1 + n1[0] * hh1, q1[1] + b1[1] * hw1 + n1[1] * hh1, q1[2] + b1[2] * hw1 + n1[2] * hh1)
                    val topL2 = floatArrayOf(q2[0] - b2[0] * hw2 + n2[0] * hh2, q2[1] - b2[1] * hw2 + n2[1] * hh2, q2[2] - b2[2] * hw2 + n2[2] * hh2)
                    val topR2 = floatArrayOf(q2[0] + b2[0] * hw2 + n2[0] * hh2, q2[1] + b2[1] * hw2 + n2[1] * hh2, q2[2] + b2[2] * hw2 + n2[2] * hh2)

                    addTriangle(triangleVerts, triangleNorms, triangleCols, topL1, topR1, topL2, n1, n1, n2, col1, col1, col2)
                    addTriangle(triangleVerts, triangleNorms, triangleCols, topR1, topR2, topL2, n1, n2, n2, col1, col2, col2)

                    // Quad 2: Bottom Ribbon Face
                    val botL1 = floatArrayOf(q1[0] - b1[0] * hw1 - n1[0] * hh1, q1[1] - b1[1] * hw1 - n1[1] * hh1, q1[2] - b1[2] * hw1 - n1[2] * hh1)
                    val botR1 = floatArrayOf(q1[0] + b1[0] * hw1 - n1[0] * hh1, q1[1] + b1[1] * hw1 - n1[1] * hh1, q1[2] + b1[2] * hw1 - n1[2] * hh1)
                    val botL2 = floatArrayOf(q2[0] - b2[0] * hw2 - n2[0] * hh2, q2[1] - b2[1] * hw2 - n2[1] * hh2, q2[2] - b2[2] * hw2 - n2[2] * hh2)
                    val botR2 = floatArrayOf(q2[0] + b2[0] * hw2 - n2[0] * hh2, q2[1] + b2[1] * hw2 - n2[1] * hh2, q2[2] + b2[2] * hw2 - n2[2] * hh2)

                    val invN1 = floatArrayOf(-n1[0], -n1[1], -n1[2])
                    val invN2 = floatArrayOf(-n2[0], -n2[1], -n2[2])
                    addTriangle(triangleVerts, triangleNorms, triangleCols, botR1, botL1, botL2, invN1, invN1, invN2, col1, col1, col2)
                    addTriangle(triangleVerts, triangleNorms, triangleCols, botR1, botL2, botR2, invN1, invN2, invN2, col1, col2, col2)

                    // Sides for solid ribbon depth
                    addTriangle(triangleVerts, triangleNorms, triangleCols, topR1, botR1, botR2, b1, b1, b2, col1, col1, col2)
                    addTriangle(triangleVerts, triangleNorms, triangleCols, topR1, botR2, topR2, b1, b2, b2, col1, col2, col2)

                    val invB1 = floatArrayOf(-b1[0], -b1[1], -b1[2])
                    val invB2 = floatArrayOf(-b2[0], -b2[1], -b2[2])
                    addTriangle(triangleVerts, triangleNorms, triangleCols, botL1, topL1, topL2, invB1, invB1, invB2, col1, col1, col2)
                    addTriangle(triangleVerts, triangleNorms, triangleCols, botL1, topL2, botL2, invB1, invB2, invB2, col1, col2, col2)
                }
            }
        }

        ribbonVertexCount = triangleVerts.size / 3
        if (ribbonVertexCount > 0) {
            val vBuf = ByteBuffer.allocateDirect(triangleVerts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            val nBuf = ByteBuffer.allocateDirect(triangleNorms.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            val cBuf = ByteBuffer.allocateDirect(triangleCols.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

            triangleVerts.forEach { vBuf.put(it) }
            triangleNorms.forEach { nBuf.put(it) }
            triangleCols.forEach { cBuf.put(it) }

            ribbonVertexBuffer = vBuf
            ribbonNormalBuffer = nBuf
            ribbonColorBuffer = cBuf
        } else {
            ribbonVertexBuffer = null
            ribbonNormalBuffer = null
            ribbonColorBuffer = null
        }
    }

    private fun cross(a: FloatArray, b: FloatArray): FloatArray {
        val x = a[1] * b[2] - a[2] * b[1]
        val y = a[2] * b[0] - a[0] * b[2]
        val z = a[0] * b[1] - a[1] * b[0]
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(0.0001f)
        return floatArrayOf(x / len, y / len, z / len)
    }

    private fun addTriangle(
        verts: MutableList<Float>,
        norms: MutableList<Float>,
        cols: MutableList<Float>,
        p1: FloatArray, p2: FloatArray, p3: FloatArray,
        n1: FloatArray, n2: FloatArray, n3: FloatArray,
        c1: Triple<Float, Float, Float>, c2: Triple<Float, Float, Float>, c3: Triple<Float, Float, Float>
    ) {
        verts.add(p1[0]); verts.add(p1[1]); verts.add(p1[2])
        norms.add(n1[0]); norms.add(n1[1]); norms.add(n1[2])
        cols.add(c1.first); cols.add(c1.second); cols.add(c1.third); cols.add(1.0f)

        verts.add(p2[0]); verts.add(p2[1]); verts.add(p2[2])
        norms.add(n2[0]); norms.add(n2[1]); norms.add(n2[2])
        cols.add(c2.first); cols.add(c2.second); cols.add(c2.third); cols.add(1.0f)

        verts.add(p3[0]); verts.add(p3[1]); verts.add(p3[2])
        norms.add(n3[0]); norms.add(n3[1]); norms.add(n3[2])
        cols.add(c3.first); cols.add(c3.second); cols.add(c3.third); cols.add(1.0f)
    }

    private fun catmullRom(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (
            (2.0f * p1) +
            (-p0 + p2) * t +
            (2.0f * p0 - 5.0f * p1 + 4.0f * p2 - p3) * t2 +
            (-p0 + 3.0f * p1 - 3.0f * p2 + p3) * t3
        )
    }

    private fun calculateAtomColor(a: Atom): Triple<Float, Float, Float> {
        return when (colorScheme) {
            ColorScheme.CPK -> {
                Triple(a.element.red, a.element.green, a.element.blue)
            }
            ColorScheme.RAINBOW -> {
                val minR = currentMolecule.minResSeq
                val maxR = currentMolecule.maxResSeq
                val t = if (maxR > minR) ((a.resSeq - minR).toFloat() / (maxR - minR)).coerceIn(0f, 1f) else 0.5f
                when {
                    t < 0.25f -> {
                        val s = t / 0.25f
                        Triple(0.15f * (1f - s) + 0.00f * s, 0.35f * (1f - s) + 0.85f * s, 0.95f)
                    }
                    t < 0.50f -> {
                        val s = (t - 0.25f) / 0.25f
                        Triple(0.00f * (1f - s) + 0.15f * s, 0.85f, 0.95f * (1f - s) + 0.35f * s)
                    }
                    t < 0.75f -> {
                        val s = (t - 0.50f) / 0.25f
                        Triple(0.15f * (1f - s) + 0.98f * s, 0.85f * (1f - s) + 0.75f * s, 0.35f * (1f - s) + 0.10f * s)
                    }
                    else -> {
                        val s = (t - 0.75f) / 0.25f
                        Triple(0.98f * (1f - s) + 0.95f * s, 0.75f * (1f - s) + 0.20f * s, 0.10f * (1f - s) + 0.20f * s)
                    }
                }
            }
            ColorScheme.SECONDARY_STRUCTURE -> {
                when {
                    a.isHelix -> Triple(0.957f, 0.247f, 0.369f) // Rose Alpha-Helix
                    a.isSheet -> Triple(0.961f, 0.620f, 0.043f) // Amber Beta-Sheet
                    a.isHetero -> Triple(0.600f, 0.650f, 0.720f) // Slate Ligand
                    else -> Triple(0.078f, 0.722f, 0.651f)       // Teal Loop / Coil
                }
            }
            ColorScheme.HYDROPHOBICITY -> {
                val hydrophobic = listOf("ALA", "VAL", "LEU", "ILE", "MET", "PHE", "TRP", "PRO")
                val polar = listOf("SER", "THR", "CYS", "ASN", "GLN", "TYR")
                val acidic = listOf("ASP", "GLU")
                val basic = listOf("LYS", "ARG", "HIS")
                when (a.resName.uppercase()) {
                    in hydrophobic -> Triple(0.961f, 0.620f, 0.043f) // Amber Gold
                    in polar -> Triple(0.12f, 0.78f, 0.70f)          // Teal
                    in acidic -> Triple(0.957f, 0.247f, 0.369f)      // Rose Red
                    in basic -> Triple(0.20f, 0.45f, 0.95f)          // Royal Blue
                    else -> Triple(0.600f, 0.650f, 0.720f)
                }
            }
            ColorScheme.CHAIN -> {
                val palette = listOf(
                    Triple(0.024f, 0.714f, 0.831f),
                    Triple(0.545f, 0.361f, 0.965f),
                    Triple(0.961f, 0.620f, 0.043f),
                    Triple(0.957f, 0.247f, 0.369f),
                    Triple(0.063f, 0.725f, 0.506f),
                    Triple(0.008f, 0.518f, 0.780f)
                )
                val hash = (a.chainId.hashCode() and 0x7FFFFFFF) % palette.size
                palette[hash]
            }
            ColorScheme.BFACTOR -> {
                val minB = currentMolecule.minB
                val maxB = currentMolecule.maxB
                val t = if (maxB > minB) ((a.tempFactor - minB) / (maxB - minB)).coerceIn(0f, 1f) else 0.5f
                when {
                    t < 0.25f -> {
                        val s = t / 0.25f
                        Triple(0.0f, s, 1.0f)
                    }
                    t < 0.50f -> {
                        val s = (t - 0.25f) / 0.25f
                        Triple(0.0f, 1.0f, 1.0f - s)
                    }
                    t < 0.75f -> {
                        val s = (t - 0.50f) / 0.25f
                        Triple(s, 1.0f, 0.0f)
                    }
                    else -> {
                        val s = (t - 0.75f) / 0.25f
                        Triple(1.0f, 1.0f - s, 0.0f)
                    }
                }
            }
            ColorScheme.RESIDUE -> {
                val hydrophobic = listOf("ALA", "VAL", "LEU", "ILE", "MET", "PHE", "TRP", "PRO")
                val polar = listOf("SER", "THR", "CYS", "ASN", "GLN", "TYR")
                val acidic = listOf("ASP", "GLU")
                val basic = listOf("LYS", "ARG", "HIS")
                when (a.resName.uppercase()) {
                    in hydrophobic -> Triple(0.984f, 0.573f, 0.235f)
                    in polar -> Triple(0.204f, 0.827f, 0.600f)
                    in acidic -> Triple(0.973f, 0.443f, 0.443f)
                    in basic -> Triple(0.376f, 0.647f, 0.980f)
                    else -> Triple(0.796f, 0.835f, 0.882f)
                }
            }
        }
    }

    private fun initShaders() {
        val sphereVertexShader = """
            uniform mat4 uMVP;
            uniform mat4 uMV;
            uniform mat4 uProj;
            uniform vec2 uViewport;
            uniform float uZoom;
            uniform float uMaxPointSize;

            attribute vec3 aPosition;
            attribute vec4 aColor;
            attribute float aRadius;

            varying vec4 vColor;
            varying float vEyeDist;

            void main() {
                vColor = aColor;
                vec4 eyePos = uMV * vec4(aPosition, 1.0);
                vEyeDist = -eyePos.z;
                gl_Position = uMVP * vec4(aPosition, 1.0);

                float dist = -eyePos.z;
                float projFactor = uViewport.y * uProj[1][1] * 0.5;
                float size = (aRadius * uZoom * projFactor) / max(dist, 1.0);
                gl_PointSize = clamp(size, 0.5, uMaxPointSize);
            }
        """.trimIndent()

        val sphereFragmentShader = """
            precision mediump float;
            varying vec4 vColor;
            varying float vEyeDist;

            uniform float uFogEnabled;
            uniform float uFogNear;
            uniform float uFogFar;
            uniform vec3 uBgColor;

            void main() {
                vec2 coord = gl_PointCoord * 2.0 - 1.0;
                float distSq = dot(coord, coord);
                if (distSq > 1.0) {
                    discard;
                }

                float z = sqrt(1.0 - distSq);
                vec3 normal = normalize(vec3(coord.x, -coord.y, z));

                vec3 lightDir = normalize(vec3(0.577, 0.577, 0.8));
                vec3 viewDir = vec3(0.0, 0.0, 1.0);
                vec3 halfDir = normalize(lightDir + viewDir);

                float ambient = 0.35;
                float diff = max(dot(normal, lightDir), 0.0) * 0.65;
                float spec = pow(max(dot(normal, halfDir), 0.0), 32.0) * 0.45;

                vec3 rgb = vColor.rgb * (ambient + diff) + vec3(spec);

                if (uFogEnabled > 0.5) {
                    float fog = clamp((vEyeDist - uFogNear) / max(uFogFar - uFogNear, 0.001), 0.0, 0.70);
                    rgb = mix(rgb, uBgColor, fog);
                }

                gl_FragColor = vec4(rgb, vColor.a);
            }
        """.trimIndent()

        val lineVertexShader = """
            uniform mat4 uMVP;
            uniform mat4 uMV;
            attribute vec3 aPosition;
            attribute vec4 aColor;
            varying vec4 vColor;
            varying float vEyeDist;

            void main() {
                vColor = aColor;
                vec4 eyePos = uMV * vec4(aPosition, 1.0);
                vEyeDist = -eyePos.z;
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """.trimIndent()

        val lineFragmentShader = """
            precision mediump float;
            varying vec4 vColor;
            varying float vEyeDist;

            uniform float uFogEnabled;
            uniform float uFogNear;
            uniform float uFogFar;
            uniform vec3 uBgColor;

            void main() {
                vec3 rgb = vColor.rgb;
                if (uFogEnabled > 0.5) {
                    float fog = clamp((vEyeDist - uFogNear) / max(uFogFar - uFogNear, 0.001), 0.0, 0.70);
                    rgb = mix(rgb, uBgColor, fog);
                }
                gl_FragColor = vec4(rgb, vColor.a);
            }
        """.trimIndent()

        val ribbonVertexShader = """
            uniform mat4 uMVP;
            uniform mat4 uMV;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec4 aColor;

            varying vec4 vColor;
            varying vec3 vNormal;
            varying float vEyeDist;

            void main() {
                vColor = aColor;
                vec4 eyePos = uMV * vec4(aPosition, 1.0);
                vEyeDist = -eyePos.z;
                vNormal = normalize(mat3(uMV) * aNormal);
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """.trimIndent()

        val ribbonFragmentShader = """
            precision mediump float;
            varying vec4 vColor;
            varying vec3 vNormal;
            varying float vEyeDist;

            uniform float uFogEnabled;
            uniform float uFogNear;
            uniform float uFogFar;
            uniform vec3 uBgColor;

            void main() {
                vec3 lightDir = normalize(vec3(0.577, 0.577, 0.8));
                vec3 n = normalize(vNormal);
                float diff = max(abs(dot(n, lightDir)), 0.35);
                vec3 rgb = vColor.rgb * (0.35 + 0.65 * diff);

                if (uFogEnabled > 0.5) {
                    float fog = clamp((vEyeDist - uFogNear) / max(uFogFar - uFogNear, 0.001), 0.0, 0.70);
                    rgb = mix(rgb, uBgColor, fog);
                }
                gl_FragColor = vec4(rgb, vColor.a);
            }
        """.trimIndent()

        sphereProgram = createProgram(sphereVertexShader, sphereFragmentShader)
        uSphereMvpLoc = GLES20.glGetUniformLocation(sphereProgram, "uMVP")
        uSphereMvLoc = GLES20.glGetUniformLocation(sphereProgram, "uMV")
        uSphereProjLoc = GLES20.glGetUniformLocation(sphereProgram, "uProj")
        uSphereViewportLoc = GLES20.glGetUniformLocation(sphereProgram, "uViewport")
        uSphereZoomLoc = GLES20.glGetUniformLocation(sphereProgram, "uZoom")
        uSphereMaxPointSizeLoc = GLES20.glGetUniformLocation(sphereProgram, "uMaxPointSize")
        uSphereFogEnabledLoc = GLES20.glGetUniformLocation(sphereProgram, "uFogEnabled")
        uSphereFogNearLoc = GLES20.glGetUniformLocation(sphereProgram, "uFogNear")
        uSphereFogFarLoc = GLES20.glGetUniformLocation(sphereProgram, "uFogFar")
        uSphereBgColorLoc = GLES20.glGetUniformLocation(sphereProgram, "uBgColor")
        aSpherePosLoc = GLES20.glGetAttribLocation(sphereProgram, "aPosition")
        aSphereColorLoc = GLES20.glGetAttribLocation(sphereProgram, "aColor")
        aSphereRadiusLoc = GLES20.glGetAttribLocation(sphereProgram, "aRadius")

        lineProgram = createProgram(lineVertexShader, lineFragmentShader)
        uLineMvpLoc = GLES20.glGetUniformLocation(lineProgram, "uMVP")
        uLineMvLoc = GLES20.glGetUniformLocation(lineProgram, "uMV")
        uLineFogEnabledLoc = GLES20.glGetUniformLocation(lineProgram, "uFogEnabled")
        uLineFogNearLoc = GLES20.glGetUniformLocation(lineProgram, "uFogNear")
        uLineFogFarLoc = GLES20.glGetUniformLocation(lineProgram, "uFogFar")
        uLineBgColorLoc = GLES20.glGetUniformLocation(lineProgram, "uBgColor")
        aLinePosLoc = GLES20.glGetAttribLocation(lineProgram, "aPosition")
        aLineColorLoc = GLES20.glGetAttribLocation(lineProgram, "aColor")

        ribbonProgram = createProgram(ribbonVertexShader, ribbonFragmentShader)
        uRibbonMvpLoc = GLES20.glGetUniformLocation(ribbonProgram, "uMVP")
        uRibbonMvLoc = GLES20.glGetUniformLocation(ribbonProgram, "uMV")
        uRibbonFogEnabledLoc = GLES20.glGetUniformLocation(ribbonProgram, "uFogEnabled")
        uRibbonFogNearLoc = GLES20.glGetUniformLocation(ribbonProgram, "uFogNear")
        uRibbonFogFarLoc = GLES20.glGetUniformLocation(ribbonProgram, "uFogFar")
        uRibbonBgColorLoc = GLES20.glGetUniformLocation(ribbonProgram, "uBgColor")
        aRibbonPosLoc = GLES20.glGetAttribLocation(ribbonProgram, "aPosition")
        aRibbonNormalLoc = GLES20.glGetAttribLocation(ribbonProgram, "aNormal")
        aRibbonColorLoc = GLES20.glGetAttribLocation(ribbonProgram, "aColor")
    }

    private fun loadShader(type: Int, shaderCode: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, shaderCode)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("Could not compile shader $type: $log")
        }
        return shader
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw RuntimeException("Could not link program: $log")
        }
        return program
    }
}

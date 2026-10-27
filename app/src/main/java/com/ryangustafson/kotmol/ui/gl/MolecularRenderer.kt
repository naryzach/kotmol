package com.ryangustafson.kotmol.ui.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.Bond
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Representation
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class MolecularRenderer : GLSurfaceView.Renderer {

    // Viewport dimensions
    private var viewportWidth = 1
    private var viewportHeight = 1

    // Matrices
    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)

    // Camera state
    var rotX = 15.0f
    var rotY = 25.0f
    var panX = 0.0f
    var panY = 0.0f
    var zoom = 1.0f

    // Molecule and visualization settings
    private var currentMolecule: Molecule = Molecule.EMPTY
    private var representation: Representation = Representation.BALL_AND_STICK
    private var colorScheme: ColorScheme = ColorScheme.CPK
    private var filterWaters: Boolean = false

    // OpenGL Buffers
    private var atomVertexBuffer: FloatBuffer? = null
    private var atomColorBuffer: FloatBuffer? = null
    private var atomRadiusBuffer: FloatBuffer? = null
    private var atomCount = 0

    private var bondVertexBuffer: FloatBuffer? = null
    private var bondColorBuffer: FloatBuffer? = null
    private var bondVertexCount = 0

    // Shader Programs
    private var sphereProgram = 0
    private var lineProgram = 0

    // Shader Uniform & Attribute Locations
    private var uSphereMvpLoc = 0
    private var uSphereMvLoc = 0
    private var uSphereProjLoc = 0
    private var uSphereViewportLoc = 0
    private var aSpherePosLoc = 0
    private var aSphereColorLoc = 0
    private var aSphereRadiusLoc = 0

    private var uLineMvpLoc = 0
    private var aLinePosLoc = 0
    private var aLineColorLoc = 0

    private var dataNeedsRebuild = false

    fun setMolecule(mol: Molecule) {
        currentMolecule = mol
        resetCamera()
        dataNeedsRebuild = true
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
            dataNeedsRebuild = true
        }
    }

    fun resetCamera() {
        rotX = 15.0f
        rotY = 25.0f
        panX = 0.0f
        panY = 0.0f
        zoom = 1.0f
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Dark slate background matching OxideMol #0B0F19
        GLES20.glClearColor(0.043f, 0.059f, 0.098f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        initShaders()
        dataNeedsRebuild = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width
        viewportHeight = height
        GLES20.glViewport(0, 0, width, height)

        val aspect = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, 45.0f, aspect, 0.5f, 2000.0f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (dataNeedsRebuild) {
            rebuildBuffers()
            dataNeedsRebuild = false
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        if (atomCount == 0) return

        // Compute Camera View Matrix
        val distance = (currentMolecule.maxExtent * 2.2f) / zoom
        Matrix.setLookAtM(
            viewMatrix, 0,
            0.0f, 0.0f, distance,
            0.0f, 0.0f, 0.0f,
            0.0f, 1.0f, 0.0f
        )

        // Compute Model Matrix (Rotation + Pan)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, panX, panY, 0.0f)
        Matrix.rotateM(modelMatrix, 0, rotX, 1.0f, 0.0f, 0.0f)
        Matrix.rotateM(modelMatrix, 0, rotY, 0.0f, 1.0f, 0.0f)

        // MVP Matrix
        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvMatrix, 0)

        // 1. Draw Bonds (Lines)
        if (bondVertexCount > 0 && representation != Representation.SPACEFILL) {
            GLES20.glUseProgram(lineProgram)
            GLES20.glUniformMatrix4fv(uLineMvpLoc, 1, false, mvpMatrix, 0)

            bondVertexBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aLinePosLoc)
            GLES20.glVertexAttribPointer(aLinePosLoc, 3, GLES20.GL_FLOAT, false, 0, bondVertexBuffer)

            bondColorBuffer?.position(0)
            GLES20.glEnableVertexAttribArray(aLineColorLoc)
            GLES20.glVertexAttribPointer(aLineColorLoc, 4, GLES20.GL_FLOAT, false, 0, bondColorBuffer)

            GLES20.glLineWidth(if (representation == Representation.STICKS) 5.0f else 3.0f)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, bondVertexCount)

            GLES20.glDisableVertexAttribArray(aLinePosLoc)
            GLES20.glDisableVertexAttribArray(aLineColorLoc)
        }

        // 2. Draw Atoms (Lit 3D Spheres using Point Sprites)
        if (atomCount > 0) {
            GLES20.glUseProgram(sphereProgram)
            GLES20.glUniformMatrix4fv(uSphereMvpLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uSphereMvLoc, 1, false, mvMatrix, 0)
            GLES20.glUniformMatrix4fv(uSphereProjLoc, 1, false, projectionMatrix, 0)
            GLES20.glUniform2f(uSphereViewportLoc, viewportWidth.toFloat(), viewportHeight.toFloat())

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
    }

    private fun rebuildBuffers() {
        val rawAtoms = currentMolecule.atoms
        if (rawAtoms.isEmpty()) {
            atomCount = 0
            bondVertexCount = 0
            return
        }

        // Filter atoms based on mode and settings
        val visibleAtoms = mutableListOf<Atom>()
        val indexRemap = IntArray(rawAtoms.size) { -1 }

        for (i in rawAtoms.indices) {
            val a = rawAtoms[i]
            if (filterWaters && a.isWater) continue
            if (representation == Representation.BACKBONE && !a.isAlphaCarbon) continue

            indexRemap[i] = visibleAtoms.size
            visibleAtoms.add(a)
        }

        atomCount = visibleAtoms.size
        if (atomCount == 0) return

        // Allocate Atom buffers
        val posBytes = ByteBuffer.allocateDirect(atomCount * 3 * 4).order(ByteOrder.nativeOrder())
        val colBytes = ByteBuffer.allocateDirect(atomCount * 4 * 4).order(ByteOrder.nativeOrder())
        val radBytes = ByteBuffer.allocateDirect(atomCount * 1 * 4).order(ByteOrder.nativeOrder())

        val posBuf = posBytes.asFloatBuffer()
        val colBuf = colBytes.asFloatBuffer()
        val radBuf = radBytes.asFloatBuffer()

        val scale = when (representation) {
            Representation.BALL_AND_STICK -> 0.35f
            Representation.SPACEFILL -> 0.95f
            Representation.STICKS -> 0.18f
            Representation.BACKBONE -> 0.45f
        }

        for (a in visibleAtoms) {
            posBuf.put(a.x)
            posBuf.put(a.y)
            posBuf.put(a.z)

            val (r, g, b) = calculateAtomColor(a)
            colBuf.put(r)
            colBuf.put(g)
            colBuf.put(b)
            colBuf.put(1.0f) // Alpha

            radBuf.put(a.element.vdwRadius * scale)
        }

        atomVertexBuffer = posBuf
        atomColorBuffer = colBuf
        atomRadiusBuffer = radBuf

        // Build Bonds
        val visibleBonds = mutableListOf<Pair<Int, Int>>()
        if (representation == Representation.BACKBONE) {
            // Build backbone trace (connect consecutive CA atoms within the same chain)
            for (i in 0 until visibleAtoms.size - 1) {
                val a1 = visibleAtoms[i]
                val a2 = visibleAtoms[i + 1]
                if (a1.chainId == a2.chainId && a2.resSeq == a1.resSeq + 1) {
                    val dx = a1.x - a2.x
                    val dy = a1.y - a2.y
                    val dz = a1.z - a2.z
                    val dist = dx * dx + dy * dy + dz * dz
                    if (dist < 25.0f) { // CA-CA peptide bond length is ~3.8 A (3.8^2 ~ 14.4)
                        visibleBonds.add(i to (i + 1))
                    }
                }
            }
        } else {
            // Standard covalent bonds
            for (bond in currentMolecule.bonds) {
                val i1 = indexRemap[bond.atom1Index]
                val i2 = indexRemap[bond.atom2Index]
                if (i1 != -1 && i2 != -1) {
                    visibleBonds.add(i1 to i2)
                }
            }
        }

        // Split each bond at midpoint for dual-tone CPK coloring
        bondVertexCount = visibleBonds.size * 4 // 2 segments x 2 vertices = 4
        if (bondVertexCount > 0) {
            val bPosBytes = ByteBuffer.allocateDirect(bondVertexCount * 3 * 4).order(ByteOrder.nativeOrder())
            val bColBytes = ByteBuffer.allocateDirect(bondVertexCount * 4 * 4).order(ByteOrder.nativeOrder())
            val bPosBuf = bPosBytes.asFloatBuffer()
            val bColBuf = bColBytes.asFloatBuffer()

            for ((i1, i2) in visibleBonds) {
                val a1 = visibleAtoms[i1]
                val a2 = visibleAtoms[i2]
                val midX = (a1.x + a2.x) * 0.5f
                val midY = (a1.y + a2.y) * 0.5f
                val midZ = (a1.z + a2.z) * 0.5f

                val (r1, g1, b1) = calculateAtomColor(a1)
                val (r2, g2, b2) = calculateAtomColor(a2)

                // Segment 1: Atom 1 to Midpoint
                bPosBuf.put(a1.x); bPosBuf.put(a1.y); bPosBuf.put(a1.z)
                bColBuf.put(r1); bColBuf.put(g1); bColBuf.put(b1); bColBuf.put(1.0f)

                bPosBuf.put(midX); bPosBuf.put(midY); bPosBuf.put(midZ)
                bColBuf.put(r1); bColBuf.put(g1); bColBuf.put(b1); bColBuf.put(1.0f)

                // Segment 2: Midpoint to Atom 2
                bPosBuf.put(midX); bPosBuf.put(midY); bPosBuf.put(midZ)
                bColBuf.put(r2); bColBuf.put(g2); bColBuf.put(b2); bColBuf.put(1.0f)

                bPosBuf.put(a2.x); bPosBuf.put(a2.y); bPosBuf.put(a2.z)
                bColBuf.put(r2); bColBuf.put(g2); bColBuf.put(b2); bColBuf.put(1.0f)
            }

            bondVertexBuffer = bPosBuf
            bondColorBuffer = bColBuf
        } else {
            bondVertexBuffer = null
            bondColorBuffer = null
        }
    }

    private fun calculateAtomColor(a: Atom): Triple<Float, Float, Float> {
        return when (colorScheme) {
            ColorScheme.CPK -> {
                Triple(a.element.red, a.element.green, a.element.blue)
            }
            ColorScheme.CHAIN -> {
                val palette = listOf(
                    Triple(0.024f, 0.714f, 0.831f), // Cyan
                    Triple(0.545f, 0.361f, 0.965f), // Violet
                    Triple(0.961f, 0.620f, 0.043f), // Amber
                    Triple(0.957f, 0.247f, 0.369f), // Rose
                    Triple(0.063f, 0.725f, 0.506f), // Emerald
                    Triple(0.008f, 0.518f, 0.780f)  // Sky
                )
                val hash = (a.chainId.hashCode() and 0x7FFFFFFF) % palette.size
                palette[hash]
            }
            ColorScheme.BFACTOR -> {
                val minB = currentMolecule.minB
                val maxB = currentMolecule.maxB
                val t = if (maxB > minB) ((a.tempFactor - minB) / (maxB - minB)).coerceIn(0f, 1f) else 0.5f
                // Thermal map: Blue -> Cyan -> Green -> Yellow -> Red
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
                    in hydrophobic -> Triple(0.984f, 0.573f, 0.235f) // Orange
                    in polar -> Triple(0.204f, 0.827f, 0.600f)       // Emerald
                    in acidic -> Triple(0.973f, 0.443f, 0.443f)      // Red
                    in basic -> Triple(0.376f, 0.647f, 0.980f)       // Blue
                    else -> Triple(0.796f, 0.835f, 0.882f)          // Slate
                }
            }
        }
    }

    private fun initShaders() {
        // --- 3D Spheres Shader (Point Sprite + Sphere Normals & Blinn-Phong Lighting) ---
        val sphereVertexShader = """
            uniform mat4 uMVP;
            uniform mat4 uMV;
            uniform mat4 uProj;
            uniform vec2 uViewport;

            attribute vec3 aPosition;
            attribute vec4 aColor;
            attribute float aRadius;

            varying vec4 vColor;
            varying float vRadius;
            varying vec4 vEyePos;

            void main() {
                vColor = aColor;
                vRadius = aRadius;
                vec4 eyePos = uMV * vec4(aPosition, 1.0);
                vEyePos = eyePos;

                gl_Position = uMVP * vec4(aPosition, 1.0);

                // Compute point sprite size proportional to radius and distance
                float dist = length(eyePos.xyz);
                float projFactor = uViewport.y * uProj[1][1] * 0.5;
                gl_PointSize = clamp((aRadius * projFactor) / dist, 4.0, 160.0);
            }
        """.trimIndent()

        val sphereFragmentShader = """
            precision mediump float;

            varying vec4 vColor;
            varying float vRadius;
            varying vec4 vEyePos;

            void main() {
                // Point coord ranges [0, 1]
                vec2 coord = gl_PointCoord * 2.0 - 1.0;
                float distSq = dot(coord, coord);
                if (distSq > 1.0) {
                    discard; // Circular sphere boundary
                }

                // Compute spherical normal in eye space
                float z = sqrt(1.0 - distSq);
                vec3 normal = normalize(vec3(coord.x, -coord.y, z));

                // Blinn-Phong Shading
                vec3 lightDir = normalize(vec3(0.577, 0.577, 0.8));
                vec3 viewDir = vec3(0.0, 0.0, 1.0);
                vec3 halfDir = normalize(lightDir + viewDir);

                float ambient = 0.35;
                float diff = max(dot(normal, lightDir), 0.0) * 0.65;
                float spec = pow(max(dot(normal, halfDir), 0.0), 32.0) * 0.45;

                vec3 rgb = vColor.rgb * (ambient + diff) + vec3(spec);
                gl_FragColor = vec4(rgb, vColor.a);
            }
        """.trimIndent()

        // --- Bond Lines Shader ---
        val lineVertexShader = """
            uniform mat4 uMVP;
            attribute vec3 aPosition;
            attribute vec4 aColor;
            varying vec4 vColor;

            void main() {
                vColor = aColor;
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """.trimIndent()

        val lineFragmentShader = """
            precision mediump float;
            varying vec4 vColor;

            void main() {
                gl_FragColor = vColor;
            }
        """.trimIndent()

        sphereProgram = createProgram(sphereVertexShader, sphereFragmentShader)
        uSphereMvpLoc = GLES20.glGetUniformLocation(sphereProgram, "uMVP")
        uSphereMvLoc = GLES20.glGetUniformLocation(sphereProgram, "uMV")
        uSphereProjLoc = GLES20.glGetUniformLocation(sphereProgram, "uProj")
        uSphereViewportLoc = GLES20.glGetUniformLocation(sphereProgram, "uViewport")
        aSpherePosLoc = GLES20.glGetAttribLocation(sphereProgram, "aPosition")
        aSphereColorLoc = GLES20.glGetAttribLocation(sphereProgram, "aColor")
        aSphereRadiusLoc = GLES20.glGetAttribLocation(sphereProgram, "aRadius")

        lineProgram = createProgram(lineVertexShader, lineFragmentShader)
        uLineMvpLoc = GLES20.glGetUniformLocation(lineProgram, "uMVP")
        aLinePosLoc = GLES20.glGetAttribLocation(lineProgram, "aPosition")
        aLineColorLoc = GLES20.glGetAttribLocation(lineProgram, "aColor")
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

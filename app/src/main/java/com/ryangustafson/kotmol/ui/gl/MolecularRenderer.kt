package com.ryangustafson.kotmol.ui.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min

/** Draws the latest [frame]. Everything in here runs on the drawing thread, only [frame] is set from outside. */
class MolecularRenderer(private val onProblem: (String) -> Unit) : GLSurfaceView.Renderer {
    @Volatile
    var frame = Frame()

    private class Shape(val program: Program, val buffer: Int, val mode: Int, vararg val attributes: Pair<String, Int>) {
        val size = attributes.sumOf { it.second }
        var count = 0
    }

    private var shapes = emptyList<Shape>()
    private var uploaded: Scene? = null
    private var width = 1
    private var height = 1
    private var maxPoint = 1f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // The surface is new, and with it everything that was in the memory of the graphics chip is gone.
        uploaded = null
        shapes = emptyList()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        maxPoint = FloatArray(2).also { GLES20.glGetFloatv(GLES20.GL_ALIASED_POINT_SIZE_RANGE, it, 0) }[1].coerceAtLeast(1f)
        val hasDepth = GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty().contains("GL_EXT_frag_depth")
        try {
            shapes = try {
                shapes(if (hasDepth) Shaders.TRUE_DEPTH else "")
            } catch (e: IllegalStateException) {
                if (hasDepth) shapes("") else throw e
            }
        } catch (e: IllegalStateException) {
            onProblem("The graphics chip of this device cannot draw structures. (${e.message?.trim()?.take(200)})")
        }
    }

    private fun shapes(start: String): List<Shape> {
        val buffers = IntArray(3).also { GLES20.glGenBuffers(3, it, 0) }
        return listOf(
            Shape(Program(Shaders.RIBBON_VERTEX, Shaders.RIBBON_FRAGMENT), buffers[0], GLES20.GL_TRIANGLE_STRIP, "aPosition" to 3, "aNormal" to 3, "aColor" to 3),
            Shape(Program(start + Shaders.STICK_VERTEX, start + Shaders.STICK_FRAGMENT), buffers[1], GLES20.GL_TRIANGLES, "aPosition" to 3, "aDirection" to 3, "aHalf" to 1, "aColor" to 3),
            Shape(Program(start + Shaders.SPHERE_VERTEX, start + Shaders.SPHERE_FRAGMENT), buffers[2], GLES20.GL_POINTS, "aPosition" to 3, "aRadius" to 1, "aColor" to 3)
        )
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = max(1, width)
        this.height = max(1, height)
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = frame
        val red = (now.background shr 16 and 0xFF) / 255f
        val green = (now.background shr 8 and 0xFF) / 255f
        val blue = (now.background and 0xFF) / 255f
        GLES20.glClearColor(red, green, blue, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (shapes.isEmpty()) return
        if (uploaded !== now.scene) {
            shapes.zip(listOf(now.scene.ribbon, now.scene.sticks, now.scene.spheres)) { shape, values -> upload(shape, values) }
            uploaded = now.scene
        }

        val view = Projection(now.camera, now.scene.molecule.maxExtent, width, height, now.coveredLeft, now.coveredBottom)
        val modelView = view.modelView()
        val projection = view.perspective()
        for (shape in shapes) {
            if (shape.count == 0) continue
            val p = shape.program
            GLES20.glUseProgram(p.id)
            GLES20.glUniformMatrix4fv(p.uniform("uModelView"), 1, false, modelView, 0)
            GLES20.glUniformMatrix4fv(p.uniform("uProjection"), 1, false, projection, 0)
            GLES20.glUniform1f(p.uniform("uZoom"), now.camera.zoom)
            GLES20.glUniform1f(p.uniform("uFocal"), view.focal)
            GLES20.glUniform1f(p.uniform("uMaxPoint"), maxPoint)
            GLES20.glUniform1f(p.uniform("uPixel"), 0.75f / view.focal)
            GLES20.glUniform1f(p.uniform("uFog"), if (now.hasFog) 1f else 0f)
            GLES20.glUniform2f(p.uniform("uFogRange"), view.fogNear, view.fogFar)
            GLES20.glUniform3f(p.uniform("uBackground"), red, green, blue)
            GLES20.glUniform2f(p.uniform("uDepth"), projection[10], projection[14])

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shape.buffer)
            var offset = 0
            for ((name, size) in shape.attributes) {
                val at = p.attribute(name)
                GLES20.glEnableVertexAttribArray(at)
                GLES20.glVertexAttribPointer(at, size, GLES20.GL_FLOAT, false, shape.size * 4, offset * 4)
                offset += size
            }
            GLES20.glDrawArrays(shape.mode, 0, shape.count)
            for ((name, _) in shape.attributes) GLES20.glDisableVertexAttribArray(p.attribute(name))
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    /** Copies in pieces, so that large structures are not in the memory of the app twice. */
    private fun upload(shape: Shape, values: FloatArray) {
        shape.count = values.size / shape.size
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shape.buffer)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, values.size * 4, null, GLES20.GL_STATIC_DRAW)
        val piece = ByteBuffer.allocateDirect(min(values.size, PIECE) * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (start in values.indices step PIECE) {
            val size = min(PIECE, values.size - start)
            piece.clear()
            piece.put(values, start, size).flip()
            GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, start * 4, size * 4, piece)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private class Program(vertex: String, fragment: String) {
        private val places = HashMap<String, Int>()

        val id = GLES20.glCreateProgram().also { program ->
            GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, vertex))
            GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(program)
            val isLinked = IntArray(1).also { GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, it, 0) }[0] != 0
            check(isLinked) { GLES20.glGetProgramInfoLog(program).orEmpty() }
        }

        /** -1, which OpenGL ignores, when this program has no such value. */
        fun uniform(name: String) = places.getOrPut(name) { GLES20.glGetUniformLocation(id, name) }

        fun attribute(name: String) = places.getOrPut(name) { GLES20.glGetAttribLocation(id, name) }

        private fun compile(type: Int, code: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
            val isCompiled = IntArray(1).also { GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, it, 0) }[0] != 0
            check(isCompiled) { GLES20.glGetShaderInfoLog(shader).orEmpty() }
            return shader
        }
    }

    private companion object {
        const val PIECE = 1 shl 18
    }
}

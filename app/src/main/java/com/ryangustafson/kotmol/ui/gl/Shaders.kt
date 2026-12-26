package com.ryangustafson.kotmol.ui.gl

/**
 * The programs of the graphics chip. Spheres and sticks are flat shapes that are turned to the eye and shaded as if they were round.
 * With TRUE_DEPTH they also cut each other like round ones. Not every chip can do that.
 */
object Shaders {
    const val TRUE_DEPTH = "#define TRUE_DEPTH\n#extension GL_EXT_frag_depth : enable\n"

    private const val FRAGMENT_START = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec3 vColor;
varying float vEyeZ;
uniform float uFog;
uniform vec2 uFogRange;
uniform vec3 uBackground;
uniform vec2 uDepth;

vec4 shade(vec3 normal, float shine) {
    vec3 light = normalize(vec3(0.577, 0.577, 0.8));
    float diffuse = max(dot(normal, light), 0.0);
    float specular = pow(max(dot(normal, normalize(light + vec3(0.0, 0.0, 1.0))), 0.0), 32.0);
    vec3 color = vColor * (0.35 + 0.65 * diffuse) + vec3(specular * shine);
    float fog = clamp((-vEyeZ - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 0.7) * uFog;
    return vec4(mix(color, uBackground, fog), 1.0);
}
"""

    /** Sets how far away the point at the height z in front of the eye is. */
    private const val SET_DEPTH = """
#ifdef TRUE_DEPTH
void setDepth(float z) {
    gl_FragDepthEXT = 0.5 * (uDepth.x * z + uDepth.y) / -z + 0.5;
}
#endif
"""

    const val SPHERE_VERTEX = """
uniform mat4 uModelView;
uniform mat4 uProjection;
uniform float uZoom;
uniform float uFocal;
uniform float uMaxPoint;
attribute vec3 aPosition;
attribute float aRadius;
attribute vec3 aColor;
varying vec3 vColor;
varying float vEyeZ;
varying float vRadius;

void main() {
    vec4 eye = uModelView * vec4(aPosition, 1.0);
    float radius = aRadius * uZoom;
    vColor = aColor;
    vEyeZ = eye.z;
    vRadius = radius;
    gl_Position = uProjection * eye;
#ifndef TRUE_DEPTH
    // As close as the front of the sphere, so that it covers the ends of its bonds.
    vec4 front = uProjection * vec4(eye.xy, min(eye.z + radius, -1.0), 1.0);
    gl_Position.z = front.z / front.w * gl_Position.w;
#endif
    gl_PointSize = clamp(2.0 * radius * uFocal / max(-eye.z, 1.0), 1.5, uMaxPoint);
}
"""

    const val SPHERE_FRAGMENT = FRAGMENT_START + SET_DEPTH + """
varying float vRadius;

void main() {
    vec2 at = gl_PointCoord * 2.0 - 1.0;
    float square = dot(at, at);
    if (square > 1.0) discard;
    float height = sqrt(1.0 - square);
    gl_FragColor = shade(vec3(at.x, -at.y, height), 0.45);
#ifdef TRUE_DEPTH
    setDepth(min(vEyeZ + height * vRadius, -0.01));
#endif
}
"""

    const val STICK_VERTEX = """
uniform mat4 uModelView;
uniform mat4 uProjection;
uniform float uZoom;
uniform float uPixel;
attribute vec3 aPosition;
attribute vec3 aDirection;
attribute float aHalf;
attribute vec3 aColor;
varying vec3 vColor;
varying float vEyeZ;
varying float vRadius;
varying float vAcross;
varying vec3 vSide;
varying vec3 vUp;

void main() {
    vec3 eye = (uModelView * vec4(aPosition, 1.0)).xyz;
    vec3 axis = normalize((uModelView * vec4(aDirection, 0.0)).xyz);
    vec3 side = cross(axis, normalize(-eye));
    side /= max(length(side), 0.0001);
    // Never thinner than a line that can be seen.
    float radius = max(abs(aHalf) * uZoom, uPixel * max(-eye.z, 1.0));
    vColor = aColor;
    vEyeZ = eye.z;
    vRadius = radius;
    vAcross = sign(aHalf);
    vSide = side;
    vUp = cross(side, axis);
    gl_Position = uProjection * vec4(eye + side * radius * vAcross, 1.0);
}
"""

    const val STICK_FRAGMENT = FRAGMENT_START + SET_DEPTH + """
varying float vRadius;
varying float vAcross;
varying vec3 vSide;
varying vec3 vUp;

void main() {
    float height = sqrt(max(1.0 - vAcross * vAcross, 0.0));
    gl_FragColor = shade(normalize(vSide * vAcross + vUp * height), 0.3);
#ifdef TRUE_DEPTH
    setDepth(min(vEyeZ + vUp.z * height * vRadius, -0.01));
#endif
}
"""

    const val RIBBON_VERTEX = """
uniform mat4 uModelView;
uniform mat4 uProjection;
attribute vec3 aPosition;
attribute vec3 aNormal;
attribute vec3 aColor;
varying vec3 vColor;
varying float vEyeZ;
varying vec3 vNormal;

void main() {
    vec4 eye = uModelView * vec4(aPosition, 1.0);
    vColor = aColor;
    vEyeZ = eye.z;
    vNormal = (uModelView * vec4(aNormal, 0.0)).xyz;
    gl_Position = uProjection * eye;
}
"""

    const val RIBBON_FRAGMENT = FRAGMENT_START + """
varying vec3 vNormal;

void main() {
    gl_FragColor = shade(normalize(vNormal), 0.2);
}
"""
}

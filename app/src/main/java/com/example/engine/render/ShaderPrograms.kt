package com.example.engine.render

import android.opengl.GLES30
import android.util.Log

object ShaderPrograms {
    private const val TAG = "MiniPlanetShaders"

    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val info = GLES30.glGetProgramInfoLog(program)
            Log.e(TAG, "Program link failed: $info")
            GLES30.glDeleteProgram(program)
            return 0
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    const val TERRAIN_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in float aEmissive;
layout(location = 4) in float aWaterDepth;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vLocalPos;
out vec3 vNormal;
out vec3 vColor;
out float vEmissive;
out float vWaterDepth;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vLocalPos = aPos;
    vNormal = normalize(mat3(uModel) * aNormal);
    vColor = aColor;
    vEmissive = aEmissive;
    vWaterDepth = aWaterDepth;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val TERRAIN_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vLocalPos;
in vec3 vNormal;
in vec3 vColor;
in float vEmissive;
in float vWaterDepth;

uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uAmbientColor;
uniform vec3 uCameraPos;
uniform vec3 uSkyColor;
uniform vec3 uAtmosphereColor;
uniform float uSunIntensity;
uniform float uAmbientIntensity;
uniform float uFogDensity;
uniform float uRoughness;
uniform float uMetallic;
uniform float uReflection;
uniform float uTexScale;
uniform float uNormalDetail;
uniform float uShadowsEnabled;
uniform float uLightningFlash;

// Brush cursor ring
uniform float uBrushActive;
uniform vec3 uBrushDir;
uniform float uBrushRadiusRad;
uniform vec3 uBrushColor;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3d(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i);
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
    float nx00 = mix(n000, n100, f.x);
    float nx10 = mix(n010, n110, f.x);
    float nx01 = mix(n001, n101, f.x);
    float nx11 = mix(n011, n111, f.x);
    float nxy0 = mix(nx00, nx10, f.y);
    float nxy1 = mix(nx01, nx11, f.y);
    return mix(nxy0, nxy1, f.z);
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    // Procedural micro-detail
    float micro = noise3d(vLocalPos * (14.0 * uTexScale));
    float macro = noise3d(vLocalPos * (4.5 * uTexScale));
    vec3 albedo = vColor * (0.90 + 0.20 * micro) * (0.94 + 0.12 * macro);

    // Subtle procedural normal perturbation
    vec3 dP = vec3(micro - 0.5, macro - 0.5, (micro + macro) * 0.5 - 0.5) * (0.28 * uNormalDetail);
    N = normalize(N + dP);

    float ndotl = dot(N, L);
    float shadowTerm = uShadowsEnabled > 0.5
        ? smoothstep(-0.12, 0.22, dot(normalize(vWorldPos), L))
        : 1.0;
    float diffuse = max(ndotl, 0.0) * shadowTerm;

    // Terminator sunset warmth
    float terminator = exp(-pow(ndotl * 3.5, 2.0)) * shadowTerm;
    vec3 warmRim = vec3(1.0, 0.48, 0.22) * terminator * 0.28;

    // Blinn-Phong / PBR-inspired specular
    vec3 H = normalize(L + V);
    float shininess = mix(96.0, 8.0, clamp(uRoughness, 0.05, 0.99));
    float spec = pow(max(dot(N, H), 0.0), shininess) * (1.0 - uRoughness * 0.8) * (0.25 + uMetallic * 0.75 + uReflection * 0.5);

    vec3 ambient = uAmbientColor * uAmbientIntensity * (0.65 + 0.35 * max(dot(N, normalize(vWorldPos)), 0.0));
    vec3 lit = albedo * (ambient + uSunColor * uSunIntensity * diffuse + warmRim)
             + uSunColor * spec * shadowTerm * 0.45;

    // Emissive magma / crystal boost
    lit += vColor * vEmissive * 1.15;

    // Storm lightning illumination
    lit += albedo * uLightningFlash * 0.85;

    // Wet shoreline darkening
    if (vWaterDepth > -0.015 && vWaterDepth < 0.02) {
        lit *= mix(0.76, 1.0, smoothstep(-0.015, 0.02, vWaterDepth));
    }

    // Atmospheric horizon haze
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
    lit = mix(lit, uAtmosphereColor, fresnel * (0.18 + uFogDensity * 0.45));

    // Distance fog
    float dist = length(uCameraPos - vWorldPos);
    float fogFactor = 1.0 - exp(-dist * uFogDensity * 0.24);
    lit = mix(lit, uSkyColor, clamp(fogFactor, 0.0, 0.55));

    // Interactive 3D Sculpt / Placement Brush Ring
    if (uBrushActive > 0.5) {
        vec3 unitLocal = normalize(vLocalPos);
        float ang = acos(clamp(dot(unitLocal, normalize(uBrushDir)), -1.0, 1.0));
        float ringWidth = max(0.012, uBrushRadiusRad * 0.08);
        float ring = 1.0 - smoothstep(0.0, ringWidth, abs(ang - uBrushRadiusRad));
        float innerGlow = (1.0 - smoothstep(0.0, uBrushRadiusRad, ang)) * 0.14;
        lit = mix(lit, uBrushColor, clamp(ring * 0.85 + innerGlow, 0.0, 0.92));
    }

    fragColor = vec4(lit, 1.0);
}
"""

    const val WATER_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;

uniform mat4 uMvp;
uniform mat4 uModel;
uniform float uTime;
uniform float uWaveHeight;
uniform float uWaveSpeed;

out vec3 vWorldPos;
out vec3 vLocalPos;
out vec3 vNormal;

void main() {
    float t = uTime * uWaveSpeed;
    vec3 dir = normalize(aPos);
    float w1 = sin(dir.x * 16.0 + t * 2.1) * cos(dir.z * 14.0 - t * 1.7);
    float w2 = sin((dir.y + dir.x) * 24.0 - t * 2.8);
    float disp = (w1 * 0.65 + w2 * 0.35) * (0.008 * uWaveHeight);
    vec3 displaced = aPos + dir * disp;

    vec4 wp = uModel * vec4(displaced, 1.0);
    vWorldPos = wp.xyz;
    vLocalPos = displaced;
    vNormal = normalize(mat3(uModel) * aNormal);
    gl_Position = uMvp * vec4(displaced, 1.0);
}
"""

    const val WATER_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vLocalPos;
in vec3 vNormal;

uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uCameraPos;
uniform vec3 uShallowColor;
uniform vec3 uDeepColor;
uniform vec3 uAtmosphereColor;
uniform float uSunIntensity;
uniform float uAmbientIntensity;
uniform float uTransparency;
uniform float uReflection;
uniform float uShorelineFoam;
uniform float uTime;
uniform float uWaveSpeed;
uniform float uIsLava;

out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    float t = uTime * uWaveSpeed;
    // Procedural wave ripple normal perturbation
    float r1 = sin(vLocalPos.x * 38.0 + t * 2.4) * cos(vLocalPos.z * 34.0 - t * 1.9);
    float r2 = cos(vLocalPos.y * 42.0 - t * 2.1);
    vec3 rippleN = normalize(N + vec3(r1, r2 * 0.5, r1 - r2) * 0.08);

    float ndotl = max(dot(rippleN, L), 0.0);
    float fresnel = pow(1.0 - max(dot(rippleN, V), 0.0), 3.2);

    vec3 baseWater = mix(uDeepColor, uShallowColor, 0.35 + 0.35 * r1 * 0.5 + fresnel * 0.35);

    vec3 H = normalize(L + V);
    float spec = pow(max(dot(rippleN, H), 0.0), 120.0) * (0.45 + uReflection * 0.85);

    vec3 color = baseWater * (uAmbientIntensity * 0.8 + uSunIntensity * ndotl * 0.85)
               + uSunColor * spec
               + uAtmosphereColor * fresnel * (0.28 + uReflection * 0.45);

    if (uIsLava > 0.5) {
        float pulse = 0.5 + 0.5 * sin(vLocalPos.x * 18.0 + vLocalPos.z * 18.0 + t * 2.5);
        color = mix(uDeepColor, uShallowColor, pulse) * (0.95 + 0.5 * pulse);
    } else {
        float foam = smoothstep(0.65, 0.98, abs(r1)) * uShorelineFoam * 0.25;
        color += vec3(foam);
    }

    float alpha = clamp(1.0 - uTransparency * 0.45 + fresnel * 0.35, 0.42, 0.96);
    if (uIsLava > 0.5) alpha = 0.98;
    fragColor = vec4(color, alpha);
}
"""

    const val ATMOSPHERE_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vNormal;

void main() {
    vWorldPos = (uModel * vec4(aPos, 1.0)).xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val ATMOSPHERE_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;

uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform vec3 uAtmosphereColor;
uniform float uGlowIntensity;
uniform float uTimeOfDayFactor; // 1 = day, 0 = night

out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    float viewDot = dot(N, V);
    float rim = pow(clamp(1.0 - abs(viewDot), 0.0, 1.0), 3.4);
    float sunFacing = smoothstep(-0.35, 0.55, dot(N, L));
    float sunsetBand = exp(-pow(dot(N, L) * 3.2, 2.0));

    vec3 haloColor = mix(uAtmosphereColor, vec3(1.0, 0.55, 0.24), sunsetBand * 0.42);
    float alpha = rim * uGlowIntensity * (0.28 + 0.72 * sunFacing) * (0.45 + 0.55 * uTimeOfDayFactor);
    fragColor = vec4(haloColor * 1.25, clamp(alpha, 0.0, 0.85));
}
"""

    const val OBJECT_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in float aEmissive;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormal;
out vec3 vColor;
out float vEmissive;
out vec3 vWorldPos;

void main() {
    vWorldPos = (uModel * vec4(aPos, 1.0)).xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vColor = aColor;
    vEmissive = aEmissive;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val OBJECT_FRAG = """#version 300 es
precision highp float;

in vec3 vNormal;
in vec3 vColor;
in float vEmissive;
in vec3 vWorldPos;

uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uAmbientColor;
uniform float uSunIntensity;
uniform float uAmbientIntensity;
uniform float uNightFactor;
uniform float uIsSelected;

out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    float diff = max(dot(N, L), 0.0);
    vec3 lit = vColor * (uAmbientColor * uAmbientIntensity + uSunColor * uSunIntensity * diff);

    // Windows glow brightly at night
    float emissiveBoost = vEmissive * (0.25 + 1.35 * uNightFactor);
    lit += vColor * emissiveBoost;

    if (uIsSelected > 0.5) {
        lit = mix(lit, vec3(0.22, 0.85, 1.0), 0.35);
    }

    fragColor = vec4(lit, 1.0);
}
"""

    const val PARTICLE_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in float aSize;
layout(location = 2) in float aAlpha;

uniform mat4 uMvp;
uniform float uPointScale;

out float vAlpha;

void main() {
    vAlpha = aAlpha;
    gl_Position = uMvp * vec4(aPos, 1.0);
    gl_PointSize = clamp(aSize * uPointScale / max(0.5, gl_Position.w), 2.0, 28.0);
}
"""

    const val PARTICLE_FRAG = """#version 300 es
precision mediump float;

in float vAlpha;
uniform vec3 uParticleColor;
uniform float uSoftCircle;

out vec4 fragColor;

void main() {
    vec2 coord = gl_PointCoord - vec2(0.5);
    float d = length(coord);
    if (d > 0.5) discard;
    float edge = uSoftCircle > 0.5 ? smoothstep(0.5, 0.08, d) : smoothstep(0.5, 0.35, d);
    fragColor = vec4(uParticleColor, vAlpha * edge);
}
"""

    const val RING_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;

uniform mat4 uMvp;
out vec3 vLocalPos;

void main() {
    vLocalPos = aPos;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val RING_FRAG = """#version 300 es
precision mediump float;

in vec3 vLocalPos;
uniform vec3 uRingColor;
out vec4 fragColor;

void main() {
    float r = length(vLocalPos.xz);
    float band = 0.55 + 0.45 * sin(r * 48.0);
    float fadeEdge = smoothstep(1.48, 1.56, r) * (1.0 - smoothstep(1.98, 2.08, r));
    fragColor = vec4(uRingColor * band, fadeEdge * 0.58);
}
"""
}

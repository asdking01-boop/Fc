package com.example.engine

/**
 * Physically Based Rendering (Cook-Torrance GGX + Schlick Fresnel + Hemisphere IBL + Stadium Floodlights),
 * GPU Skeletal Skinning (15 bones), and OpenGL ES 3.0 GPU-Instanced Crowd Shaders.
 */
object PBRShaders {

    // ==================== 1. STATIC WORLD PBR SHADER (Pitch, Stadium, Goals, Ball, Shadows) ====================
    const val WORLD_VERTEX_ES2 = """
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec2 aTexCoord;

        uniform mat4 uMvpMatrix;
        uniform mat4 uModelMatrix;
        uniform float uNetRipple;
        uniform float uTime;

        varying vec3 vNormal;
        varying vec2 vTexCoord;
        varying vec3 vWorldPos;

        void main() {
            vec3 pos = aPosition;
            if (uNetRipple > 0.001) {
                float wave = sin(pos.z * 5.0 + uTime * 14.0) * cos(pos.y * 4.0 + uTime * 11.0);
                pos.x += wave * uNetRipple * 0.22;
            }
            vec4 worldPos = uModelMatrix * vec4(pos, 1.0);
            vWorldPos = worldPos.xyz;
            vNormal = normalize(mat3(uModelMatrix) * aNormal);
            vTexCoord = aTexCoord;
            gl_Position = uMvpMatrix * vec4(pos, 1.0);
        }
    """

    // ==================== 2. GPU SKELETAL SKINNING PBR SHADER (GLB Footballers) ====================
    const val SKINNED_VERTEX_ES2 = """
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec2 aTexCoord;
        attribute vec4 aJoints;
        attribute vec4 aWeights;

        uniform mat4 uVpMatrix;
        uniform mat4 uModelMatrix;
        uniform mat4 uBoneMatrices[15];

        varying vec3 vNormal;
        varying vec2 vTexCoord;
        varying vec3 vWorldPos;

        void main() {
            int j0 = int(aJoints.x + 0.5);
            int j1 = int(aJoints.y + 0.5);
            int j2 = int(aJoints.z + 0.5);
            int j3 = int(aJoints.w + 0.5);

            mat4 skinMat =
                uBoneMatrices[j0] * aWeights.x +
                uBoneMatrices[j1] * aWeights.y +
                uBoneMatrices[j2] * aWeights.z +
                uBoneMatrices[j3] * aWeights.w;

            vec4 skinnedPos = skinMat * vec4(aPosition, 1.0);
            vec3 skinnedNorm = normalize(mat3(skinMat) * aNormal);

            vec4 worldPos = uModelMatrix * skinnedPos;
            vWorldPos = worldPos.xyz;
            vNormal = normalize(mat3(uModelMatrix) * skinnedNorm);
            vTexCoord = aTexCoord;
            gl_Position = uVpMatrix * worldPos;
        }
    """

    // ==================== SHARED COOK-TORRANCE PBR FRAGMENT SHADER ====================
    const val PBR_FRAGMENT_ES2 = """
        precision highp float;

        uniform vec4 uColor;
        uniform int uUseTexture;
        uniform sampler2D uTexture;
        uniform float uMetallic;
        uniform float uRoughness;
        uniform float uEmissive;
        uniform vec3 uLightDir;
        uniform vec3 uLightColor;
        uniform vec3 uSkyColor;
        uniform vec3 uGroundColor;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform vec3 uCameraPos;
        uniform float uWetness;

        varying vec3 vNormal;
        varying vec2 vTexCoord;
        varying vec3 vWorldPos;

        const float PI = 3.14159265;

        float distributionGGX(vec3 N, vec3 H, float roughness) {
            float a = roughness * roughness;
            float a2 = a * a;
            float NdotH = max(dot(N, H), 0.0);
            float denom = (NdotH * NdotH * (a2 - 1.0) + 1.0);
            return a2 / max(PI * denom * denom, 0.0001);
        }

        vec3 fresnelSchlick(float cosTheta, vec3 F0) {
            return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
        }

        vec3 evalLight(vec3 N, vec3 V, vec3 L, vec3 radiance, vec3 albedo, float rough, float metal, vec3 F0) {
            vec3 H = normalize(V + L);
            float NdotL = max(dot(N, L), 0.0);
            if (NdotL <= 0.0) return vec3(0.0);
            float D = distributionGGX(N, H, rough);
            vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
            float NdotV = max(dot(N, V), 0.05);
            float k = (rough + 1.0);
            k = (k * k) * 0.125;
            float G = (NdotV / (NdotV * (1.0 - k) + k)) * (NdotL / (NdotL * (1.0 - k) + k));
            vec3 specular = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001);
            vec3 kD = (vec3(1.0) - F) * (1.0 - metal);
            return (kD * albedo / PI + specular) * radiance * NdotL;
        }

        void main() {
            vec4 tex = (uUseTexture == 1) ? texture2D(uTexture, vTexCoord) : vec4(1.0);
            vec4 baseCol = tex * uColor;
            if (baseCol.a < 0.02) discard;

            vec3 albedo = baseCol.rgb;
            vec3 N = normalize(vNormal);
            vec3 V = normalize(uCameraPos - vWorldPos);

            float rough = clamp(uRoughness - uWetness * 0.24, 0.12, 0.98);
            float metal = clamp(uMetallic, 0.0, 1.0);
            vec3 F0 = mix(vec3(0.04), albedo, metal);

            // Primary sun / stadium floodlight key light
            vec3 Lo = evalLight(N, V, normalize(uLightDir), uLightColor * 2.45, albedo, rough, metal, F0);

            // Secondary stadium floodlight fill from opposite tower for authentic 3D rim definition
            vec3 floodL = normalize(vec3(-uLightDir.x * 0.7, 0.82, -uLightDir.z * 0.7 + 0.35));
            Lo += evalLight(N, V, floodL, uSkyColor * 0.95, albedo, rough, metal, F0);

            // Hemisphere Sky + Turf Bounce IBL ambient
            float hemi = N.y * 0.5 + 0.5;
            vec3 ambientLight = mix(uGroundColor, uSkyColor, hemi) * (0.62 - metal * 0.22);
            // Subtle grazing rim sheen under floodlights
            float rim = pow(1.0 - max(dot(N, V), 0.0), 3.2) * (0.18 + uWetness * 0.18);
            vec3 color = ambientLight * albedo + Lo + uSkyColor * rim + albedo * uEmissive;

            // Filmic ACES-inspired tone mapping for crisp next-gen contrast
            color = (color * (2.51 * color + 0.03)) / (color * (2.43 * color + 0.59) + 0.14);

            // Exponential atmospheric stadium haze
            float dist = length(uCameraPos - vWorldPos);
            float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.45)), 0.30, 1.0);
            vec3 finalRgb = mix(uFogColor, color, fogFactor);

            gl_FragColor = vec4(finalRgb, baseCol.a);
        }
    """

    // ==================== 3. OPENGL ES 3.0 GPU-INSTANCED SPECTATOR CROWD SHADERS ====================
    const val CROWD_VERTEX_ES3 = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aTexCoord;
        // Per-instance attributes (divisor = 1)
        layout(location = 3) in vec4 aInstPosYaw;    // xyz = world seat pos, w = yaw radians
        layout(location = 4) in vec4 aInstColorPhase;// rgb = jersey/scarf tint, w = anim phase

        uniform mat4 uVpMatrix;
        uniform float uTime;
        uniform float uExcitement;

        out vec3 vNormal;
        out vec2 vTexCoord;
        out vec3 vTint;
        out vec3 vWorldPos;

        void main() {
            float yaw = aInstPosYaw.w;
            float c = cos(yaw);
            float s = sin(yaw);
            float phase = aInstColorPhase.w;

            // Natural stadium cheering bounce & swaying motion
            float jump = abs(sin(uTime * (2.2 + uExcitement * 7.0) + phase)) * (0.06 + uExcitement * 0.36);
            vec3 localPos = aPosition;
            // Raise arms/upper silhouette subtly on excitement
            if (localPos.y > 0.65) {
                localPos.y += jump * 0.45;
            }

            vec3 rotPos = vec3(localPos.x * c - localPos.z * s, localPos.y + jump, localPos.x * s + localPos.z * c);
            vec3 rotNorm = vec3(aNormal.x * c - aNormal.z * s, aNormal.y, aNormal.x * s + aNormal.z * c);

            vec3 worldPos = aInstPosYaw.xyz + rotPos;
            vWorldPos = worldPos;
            vNormal = normalize(rotNorm);
            vTexCoord = aTexCoord;
            vTint = aInstColorPhase.rgb;
            gl_Position = uVpMatrix * vec4(worldPos, 1.0);
        }
    """

    const val CROWD_FRAGMENT_ES3 = """#version 300 es
        precision mediump float;

        uniform sampler2D uTexture;
        uniform vec3 uLightDir;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform vec3 uCameraPos;

        in vec3 vNormal;
        in vec2 vTexCoord;
        in vec3 vTint;
        in vec3 vWorldPos;

        out vec4 fragColor;

        void main() {
            vec4 tex = texture(uTexture, vTexCoord);
            // Multiply jersey area (high green/blue neutral clothing) with fan club color while preserving skin/hair
            vec3 tinted = (vTexCoord.y < 0.42) ? tex.rgb : mix(tex.rgb, tex.rgb * vTint, 0.78);
            float diff = max(dot(normalize(vNormal), normalize(uLightDir)), 0.0);
            vec3 lit = tinted * (0.46 + diff * 0.62);
            float dist = length(uCameraPos - vWorldPos);
            float fog = clamp(exp(-pow(dist * uFogDensity, 1.45)), 0.34, 1.0);
            fragColor = vec4(mix(uFogColor, lit, fog), 1.0);
        }
    """
}

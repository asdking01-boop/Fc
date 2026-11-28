package com.example.engine

/**
 * Physically Based Rendering (Cook-Torrance GGX + Schlick Fresnel + Tangent-Space Normal Mapping +
 * Subsurface Scattering Skin Shader + Anisotropic Grass Mowing Stripes + Ambient Occlusion +
 * Hemisphere Sky/Turf IBL), 15-bone GPU Skeletal Skinning, and OpenGL ES 3.0 GPU-Instanced Crowd Shaders.
 */
object PBRShaders {

    // ==================== 1. STATIC WORLD PBR VERTEX SHADER ====================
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
                float wave = sin(pos.z * 5.2 + uTime * 15.0) * cos(pos.y * 4.2 + uTime * 11.5);
                pos.x += wave * uNetRipple * 0.24;
            }
            vec4 worldPos = uModelMatrix * vec4(pos, 1.0);
            vWorldPos = worldPos.xyz;
            vNormal = normalize(mat3(uModelMatrix) * aNormal);
            vTexCoord = aTexCoord;
            gl_Position = uMvpMatrix * vec4(pos, 1.0);
        }
    """

    // ==================== 2. GPU SKELETAL SKINNING PBR VERTEX SHADER ====================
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

    // ==================== SHARED NEXT-GEN PBR FRAGMENT SHADER ====================
    const val PBR_FRAGMENT_ES2 = """
        precision highp float;

        uniform vec4 uColor;
        uniform int uUseTexture;
        uniform sampler2D uTexture;
        uniform int uUseNormalMap;
        uniform sampler2D uNormalMap;
        uniform float uNormalScale;
        uniform float uDetailTile;
        uniform int uPitchMode;
        uniform int uPlayerMatMode;
        uniform int uIsGoalkeeper;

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

        vec3 evalPbrLight(vec3 N, vec3 V, vec3 L, vec3 radiance, vec3 albedo, float rough, float metal, vec3 F0, float sssWeight) {
            vec3 H = normalize(V + L);
            float rawNdotL = dot(N, L);
            float NdotL = max(rawNdotL, 0.0);

            // Warm Subsurface Scattering (SSS) wrap lighting for realistic human footballer skin
            vec3 diffuseTerm;
            if (sssWeight > 0.01) {
                float wrapNdotL = clamp((rawNdotL + 0.38) / 1.38, 0.0, 1.0);
                float terminator = smoothstep(-0.32, 0.22, rawNdotL) * (1.0 - smoothstep(0.05, 0.55, rawNdotL));
                vec3 sssTint = vec3(0.95, 0.34, 0.22) * terminator * 0.26 * sssWeight;
                diffuseTerm = (albedo / PI) * (wrapNdotL + sssTint);
            } else {
                diffuseTerm = (albedo / PI) * NdotL;
            }

            vec3 specular = vec3(0.0);
            if (NdotL > 0.0) {
                float D = distributionGGX(N, H, rough);
                vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
                float NdotV = max(dot(N, V), 0.05);
                float k = (rough + 1.0);
                k = (k * k) * 0.125;
                float G = (NdotV / (NdotV * (1.0 - k) + k)) * (NdotL / (NdotL * (1.0 - k) + k));
                specular = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001) * NdotL;
            }

            vec3 Fdiff = fresnelSchlick(max(dot(H, V), 0.0), F0);
            vec3 kD = (vec3(1.0) - Fdiff) * (1.0 - metal);
            return (kD * diffuseTerm + specular) * radiance;
        }

        vec3 perturbNormal(vec3 baseN, vec2 uv, float scale) {
            vec3 mapN = texture2D(uNormalMap, uv).xyz * 2.0 - 1.0;
            mapN.xy *= scale;
            vec3 up = (abs(baseN.y) < 0.96) ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
            vec3 T = normalize(cross(up, baseN));
            vec3 B = cross(baseN, T);
            return normalize(T * mapN.x + B * mapN.y + baseN * max(mapN.z, 0.1));
        }

        void main() {
            vec4 tex = (uUseTexture == 1) ? texture2D(uTexture, vTexCoord) : vec4(1.0);
            vec4 baseCol = tex * uColor;
            if (baseCol.a < 0.02) discard;

            vec3 albedo = baseCol.rgb;
            vec3 N = normalize(vNormal);
            vec3 V = normalize(uCameraPos - vWorldPos);

            float rough = uRoughness;
            float metal = uMetallic;
            float sssWeight = 0.0;
            float clothFuzz = 0.0;
            float ao = 1.0;

            // Optional tangent-space normal map perturbation (tiling grass blades or player fabric/skin detail)
            if (uUseNormalMap == 1) {
                N = perturbNormal(N, vTexCoord * uDetailTile, uNormalScale);
            }

            // Realistic Anisotropic Alternating Mowing Stripes on the 105m x 68m Pitch (ZERO checkerboard!)
            if (uPitchMode == 1) {
                // 18 crisp alternating mow bands along X (105m length -> ~5.83m wide stripes)
                float stripeIdx = floor((vWorldPos.x + 52.5) / 5.8333);
                float mowDir = (mod(stripeIdx, 2.0) < 0.5) ? 1.0 : -1.0;
                // Blades brushed in opposite directions tilt the micro-normal slightly, creating real sunlight mow contrast
                N = normalize(N + vec3(mowDir * 0.13, 0.0, 0.02));
                // Subtle stadium bowl edge ambient occlusion beyond the touchlines
                float edgeX = smoothstep(51.0, 62.0, abs(vWorldPos.x));
                float edgeZ = smoothstep(32.5, 42.0, abs(vWorldPos.z));
                ao = 1.0 - max(edgeX, edgeZ) * 0.28;
                // Rain sheen pools slightly along grass blades
                rough = clamp(0.84 - uWetness * 0.34 + mowDir * 0.04, 0.24, 0.94);
            }

            // Per-Region PBR Material & Realistic Skin Shader for Rigged GLB Footballers
            if (uPlayerMatMode == 1) {
                float u = vTexCoord.x;
                float v = vTexCoord.y;
                if (u < 0.50 && v >= 0.50) {
                    // Face & Ears: warm subsurface skin scattering
                    rough = 0.42; metal = 0.0; sssWeight = 1.0;
                } else if (u >= 0.50 && u < 0.75 && v >= 0.75) {
                    // Exposed Skin Limbs (neck, arms, knees): warm athletic skin with sweat sheen
                    rough = 0.38; metal = 0.0; sssWeight = 0.92;
                } else if (u >= 0.75 && v >= 0.75) {
                    // Hands OR Goalkeeper Padded Latex Gloves
                    if (uIsGoalkeeper == 1) {
                        rough = 0.58; metal = 0.02; sssWeight = 0.0;
                    } else {
                        rough = 0.40; metal = 0.0; sssWeight = 0.90;
                    }
                } else if (u >= 0.75 && v >= 0.50 && v < 0.75) {
                    // Streamlined Football Boots: glossy synthetic leather
                    rough = 0.22; metal = 0.14; sssWeight = 0.0;
                } else if (u >= 0.50 && u < 0.75 && v >= 0.50 && v < 0.75) {
                    // Hair: soft dark sheen
                    rough = 0.54; metal = 0.0; sssWeight = 0.0;
                } else {
                    // Breathable Matte Jersey, Shorts & Ribbed Socks with subtle cloth sheen
                    rough = 0.84; metal = 0.0; clothFuzz = 0.14;
                }
                // Ground-contact Ambient Occlusion near turf + subtle under-chin/core cavity AO
                float groundAo = smoothstep(0.0, 0.38, vWorldPos.y);
                ao = mix(0.68, 1.0, groundAo);
            }

            rough = clamp(rough - uWetness * 0.20, 0.14, 0.97);
            metal = clamp(metal, 0.0, 1.0);
            vec3 F0 = mix(vec3(0.04), albedo, metal);

            // Key Sun / Primary Floodlight
            vec3 Lkey = normalize(uLightDir);
            vec3 Lo = evalPbrLight(N, V, Lkey, uLightColor * 2.55, albedo, rough, metal, F0, sssWeight);

            // Secondary opposing stadium floodlight rim/fill for crisp broadcast 3D separation
            vec3 Lfill = normalize(vec3(-Lkey.x * 0.72, 0.78, -Lkey.z * 0.68 + 0.36));
            Lo += evalPbrLight(N, V, Lfill, uSkyColor * 0.88, albedo, rough, metal, F0, sssWeight * 0.5);

            // Hemisphere Sky + Turf Bounce IBL multiplied by Ambient Occlusion
            float hemi = N.y * 0.5 + 0.5;
            vec3 ambientLight = mix(uGroundColor, uSkyColor, hemi) * (0.64 - metal * 0.22) * ao;

            // Subtle grazing Fresnel cloth fuzz & floodlight rim sheen
            float fresnelRim = pow(1.0 - max(dot(N, V), 0.0), 3.4);
            vec3 rimLight = uSkyColor * fresnelRim * (0.14 + clothFuzz + uWetness * 0.16) * ao;

            vec3 color = ambientLight * albedo + Lo + rimLight + albedo * uEmissive;

            // Filmic ACES tone mapping for rich broadcast dynamic range
            color = (color * (2.51 * color + 0.03)) / (color * (2.43 * color + 0.59) + 0.14);

            // Atmospheric stadium aerial perspective
            float dist = length(uCameraPos - vWorldPos);
            float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.45)), 0.32, 1.0);
            vec3 finalRgb = mix(uFogColor, color, fogFactor);

            gl_FragColor = vec4(finalRgb, baseCol.a);
        }
    """

    // ==================== 3. OPENGL ES 3.0 GPU-INSTANCED REALISTIC CROWD SHADERS ====================
    const val CROWD_VERTEX_ES3 = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aTexCoord;
        // Per-instance attributes (divisor = 1)
        layout(location = 3) in vec4 aInstPosYaw;    // xyz = world seat pos, w = yaw radians
        layout(location = 4) in vec4 aInstColorPhase;// rgb = jersey/jacket color, w = phase + skinSeed

        uniform mat4 uVpMatrix;
        uniform float uTime;
        uniform float uExcitement;

        out vec3 vNormal;
        out vec2 vTexCoord;
        out vec3 vTint;
        out vec3 vWorldPos;
        out float vSkinSeed;
        out float vRowAo;

        void main() {
            float yaw = aInstPosYaw.w;
            float c = cos(yaw);
            float s = sin(yaw);
            float phase = aInstColorPhase.w;
            vSkinSeed = fract(phase * 3.713);

            // Natural staggered stadium crowd cheering, standing & clapping wave
            float wave = sin(uTime * (2.1 + uExcitement * 6.8) + phase);
            float jump = abs(wave) * (0.045 + uExcitement * 0.34);
            vec3 localPos = aPosition;

            // Animate arms raising/clapping when fans cheer
            if (abs(localPos.x) > 0.22 && localPos.y > 0.58) {
                localPos.y += (0.05 + uExcitement * 0.22) * (0.5 + 0.5 * wave);
            }
            // Subtle natural torso lean/sway
            localPos.x += sin(uTime * 1.4 + phase) * 0.025 * localPos.y;

            vec3 rotPos = vec3(localPos.x * c - localPos.z * s, localPos.y + jump, localPos.x * s + localPos.z * c);
            vec3 rotNorm = vec3(aNormal.x * c - aNormal.z * s, aNormal.y, aNormal.x * s + aNormal.z * c);

            vec3 worldPos = aInstPosYaw.xyz + rotPos;
            vWorldPos = worldPos;
            vNormal = normalize(rotNorm);
            vTexCoord = aTexCoord;
            vTint = aInstColorPhase.rgb;
            // Subtle tiered depth AO (seats under roof canopy get richer shadow depth)
            vRowAo = clamp(0.76 + (aInstPosYaw.y / 18.0) * 0.24, 0.72, 1.0);
            gl_Position = uVpMatrix * vec4(worldPos, 1.0);
        }
    """

    const val CROWD_FRAGMENT_ES3 = """#version 300 es
        precision mediump float;

        uniform sampler2D uTexture;
        uniform vec3 uLightDir;
        uniform vec3 uSkyColor;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform vec3 uCameraPos;

        in vec3 vNormal;
        in vec2 vTexCoord;
        in vec3 vTint;
        in vec3 vWorldPos;
        in float vSkinSeed;
        in float vRowAo;

        out vec4 fragColor;

        void main() {
            vec4 tex = texture(uTexture, vTexCoord);
            vec3 col = tex.rgb;
            if (vTexCoord.y < 0.20) {
                // Hair variation across dark brown, black, chestnut, blonde
                vec3 hairTone = mix(vec3(0.10, 0.08, 0.07), vec3(0.45, 0.34, 0.20), vSkinSeed);
                col = hairTone;
            } else if (vTexCoord.y < 0.41) {
                // Diverse natural spectator skin tones
                vec3 skinTone = mix(vec3(0.55, 0.35, 0.24), vec3(0.92, 0.75, 0.62), fract(vSkinSeed * 2.3));
                col = tex.rgb * skinTone;
            } else if (vTexCoord.y < 0.80) {
                // Team jersey / jacket / casual stadium attire
                col = mix(tex.rgb, tex.rgb * vTint, 0.84);
            }

            vec3 N = normalize(vNormal);
            float diff = max(dot(N, normalize(uLightDir)), 0.0);
            float hemi = N.y * 0.5 + 0.5;
            vec3 lit = col * ((0.36 + hemi * 0.24) * uSkyColor + vec3(diff * 0.72)) * vRowAo;
            // Filmic contrast
            lit = (lit * (2.51 * lit + 0.03)) / (lit * (2.43 * lit + 0.59) + 0.14);

            float dist = length(uCameraPos - vWorldPos);
            float fog = clamp(exp(-pow(dist * uFogDensity, 1.45)), 0.34, 1.0);
            fragColor = vec4(mix(uFogColor, lit, fog), 1.0);
        }
    """
}

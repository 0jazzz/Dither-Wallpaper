precision highp float;

varying vec2 vUv;
uniform vec2 uResolution;
uniform float uTime;
uniform int uEnableTrail;        // 1: Enabled, 0: Disabled
uniform int uEnableRipple;       // 1: Enabled, 0: Disabled
uniform int uActiveTrailCount;   // Fast early break for trail loop
uniform vec4 uMouseTrail[32];    // [x, y, vx, vy]
uniform vec4 uRipples[8];         // [x, y, age, active]
uniform float uFlowSpeed;        // Fluid flow speed multiplier (default 0.05)
uniform float uWaveAmplitude;    // Wave turbulence amplitude (default 0.12)
uniform float uRippleSpeed;      // Tap ripple expansion speed (default 0.40)
uniform float uPixelSize;        // Dither pixel scale
uniform int uColorTheme;          // 0: Monochrome, 1: Cyberpunk, 2: Emerald, 3: OLED Gold
uniform sampler2D uBayerTex;     // 8x8 Bayer Hardware Texture

// Simplex/Perlin noise functions (1:1 from Linux engine.cpp)
vec4 mod289(vec4 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }
vec4 taylorInvSqrt(vec4 r) { return 1.79284291400159 - 0.85373472095314 * r; }
vec2 fade(vec2 t) { return t * t * t * (t * (t * 6.0 - 15.0) + 10.0); }

float cnoise(vec2 P) {
    vec4 Pi = floor(P.xyxy) + vec4(0.0, 0.0, 1.0, 1.0);
    vec4 Pf = fract(P.xyxy) - vec4(0.0, 0.0, 1.0, 1.0);
    Pi = mod289(Pi);
    vec4 ix = Pi.xzxz; vec4 iy = Pi.yyww;
    vec4 fx = Pf.xzxz; vec4 fy = Pf.yyww;
    vec4 i = permute(permute(ix) + iy);
    vec4 gx = fract(i * (1.0 / 41.0)) * 2.0 - 1.0;
    vec4 gy = abs(gx) - 0.5;
    vec4 tx = floor(gx + 0.5);
    gx = gx - tx;
    vec2 g00 = vec2(gx.x, gy.x); vec2 g10 = vec2(gx.y, gy.y);
    vec2 g01 = vec2(gx.z, gy.z); vec2 g11 = vec2(gx.w, gy.w);
    vec4 norm = taylorInvSqrt(vec4(dot(g00, g00), dot(g01, g01), dot(g10, g10), dot(g11, g11)));
    g00 *= norm.x; g01 *= norm.y; g10 *= norm.z; g11 *= norm.w;
    float n00 = dot(g00, vec2(fx.x, fy.x)); float n10 = dot(g10, vec2(fx.y, fy.y));
    float n01 = dot(g01, vec2(fx.z, fy.z)); float n11 = dot(g11, vec2(fx.w, fy.w));
    vec2 fade_xy = fade(Pf.xy);
    vec2 n_x = mix(vec2(n00, n01), vec2(n10, n11), fade_xy.x);
    return 2.3 * mix(n_x.x, n_x.y, fade_xy.y);
}

float fbm(vec2 p) {
    float value = 0.0;
    float amp = 1.0;
    float freq = 3.0;
    for (int i = 0; i < 4; i++) {
        value += amp * abs(cnoise(p));
        p *= freq;
        amp *= uWaveAmplitude;
    }
    return value;
}

float pattern(vec2 p) {
    vec2 p2 = p - uTime * uFlowSpeed;
    return fbm(p + fbm(p2));
}

vec3 processFluid(vec2 fragCoord) {
    vec2 uv = fragCoord / uResolution.xy;
    vec2 centeredUv = uv - 0.5;
    
    float aspect = uResolution.x / uResolution.y;
    centeredUv.x *= aspect;

    vec2 totalVel = vec2(0.0);
    float totalWeight = 0.0;
    float peakWeight = 0.0;

    // Optimized Touch Spline Trails (early break when points are empty)
    if (uEnableTrail == 1 && uActiveTrailCount > 1) {
        for (int i = 0; i < 31; i++) {
            if (i >= uActiveTrailCount - 1) break;
            vec4 trail1 = uMouseTrail[i];
            vec4 trail2 = uMouseTrail[i + 1];
            if (trail1.x == 0.0 && trail1.y == 0.0) continue;

            vec2 p1 = (trail1.xy / uResolution.xy - 0.5) * vec2(1.0, -1.0);
            p1.x *= aspect;
            vec2 p2 = (trail2.xy / uResolution.xy - 0.5) * vec2(1.0, -1.0);
            p2.x *= aspect;

            vec2 pa = centeredUv - p1, ba = p2 - p1;
            float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.000001), 0.0, 1.0);
            float d = length(pa - ba * h);
            float sigma = 0.035;
            float weight = exp(-(d * d) / (sigma * sigma));
            float age = mix(pow(1.0 - (float(i) / 31.0), 2.0), pow(1.0 - (float(i + 1) / 31.0), 2.0), h);
            weight *= age;

            totalWeight += weight;
            peakWeight = max(peakWeight, weight);
            vec2 vel = mix(vec2(trail1.z, -trail1.w), vec2(trail2.z, -trail2.w), h) * 0.0002;
            totalVel += vel * weight;
        }
    }

    // Tap Ripples
    if (uEnableRipple == 1) {
        for (int i = 0; i < 8; i++) {
            vec4 r = uRipples[i];
            if (r.w > 0.0) {
                vec2 p = (r.xy / uResolution.xy - 0.5) * vec2(1.0, -1.0);
                p.x *= aspect;
                vec2 dir = centeredUv - p;
                float dist = length(dir);
                if (dist < 0.0001) continue;
                dir = normalize(dir);

                float age = r.z;
                float radius = age * uRippleSpeed;
                float sigma = 0.04 + age * 0.02;
                float waveDist = abs(dist - radius);
                float weight = exp(-(waveDist * waveDist) / (sigma * sigma));
                float fade = pow(clamp(1.0 - (age / 2.0), 0.0, 1.0), 1.5);

                vec2 vel = dir * 0.06;
                totalWeight += weight * fade;
                peakWeight = max(peakWeight, weight * fade);
                totalVel += vel * weight * fade;
            }
        }
    }

    vec2 uvDisplacement = vec2(0.0);
    if (totalWeight > 0.001) {
        uvDisplacement = clamp((totalVel / totalWeight) * peakWeight, vec2(-0.12), vec2(0.12));
    }
    centeredUv -= uvDisplacement;
    float f = pattern(centeredUv) + (pow(peakWeight, 4.0) * 0.12);
    return mix(vec3(0.0), vec3(1.0), clamp(f, 0.0, 1.0));
}

vec3 applyDither(vec2 fragCoord, vec3 color) {
    vec2 bayerUv = (floor(fragCoord / uPixelSize) + 0.5) / 8.0;
    float threshold = texture2D(uBayerTex, bayerUv).r - 0.25;
    color += vec3(threshold * (1.0 / 3.0));
    color = clamp(color - 0.2, 0.0, 1.0);
    return floor(color * 3.0 + 0.5) / 3.0;
}

vec3 applyPalette(vec3 ditheredVal) {
    float intensity = ditheredVal.r;

    if (uColorTheme == 1) {
        // Cyberpunk Neon
        vec3 col0 = vec3(0.05, 0.02, 0.12);
        vec3 col1 = vec3(0.95, 0.10, 0.55);
        vec3 col2 = vec3(0.00, 0.95, 0.90);
        return mix(col0, mix(col1, col2, step(0.6, intensity)), step(0.2, intensity));
    } else if (uColorTheme == 2) {
        // Emerald Synth
        vec3 col0 = vec3(0.02, 0.08, 0.04);
        vec3 col1 = vec3(0.10, 0.70, 0.40);
        vec3 col2 = vec3(0.70, 1.00, 0.80);
        return mix(col0, mix(col1, col2, step(0.6, intensity)), step(0.2, intensity));
    } else if (uColorTheme == 3) {
        // OLED Amber Gold
        vec3 col0 = vec3(0.00, 0.00, 0.00);
        vec3 col1 = vec3(0.90, 0.55, 0.10);
        vec3 col2 = vec3(1.00, 0.90, 0.50);
        return mix(col0, mix(col1, col2, step(0.6, intensity)), step(0.2, intensity));
    }

    return ditheredVal;
}

void main() {
    vec2 fragCoord = gl_FragCoord.xy;
    vec2 uvPixel = uPixelSize * floor(fragCoord / uPixelSize);
    vec3 rgb = processFluid(uvPixel);
    vec3 dithered = applyDither(fragCoord, rgb);
    gl_FragColor = vec4(applyPalette(dithered), 1.0);
}

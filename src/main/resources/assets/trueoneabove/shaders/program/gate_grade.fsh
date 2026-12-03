#version 150

// The Gate of Babylon's film look: bloom, white-gold anamorphic lens streaks, a cool/warm grade, the world
// sinking into night around the light (night-for-day), vignette, grain, chromatic aberration at the edges,
// impact flashes, and black-and-white "ink" impact frames.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform vec2 InSize;
uniform float Time;
uniform float Intensity;
uniform float Flash;
uniform float Aberration;
uniform float Quality;
uniform float Night;
uniform float Ink;

out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

// only what is bright enough to bloom
vec3 bright(vec2 uv) {
    vec3 c = texture(DiffuseSampler, uv).rgb;
    return c * smoothstep(0.6, 1.0, luma(c));
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 uv = texCoord;
    vec2 d = uv - 0.5;
    float r2 = dot(d, d);

    // chromatic aberration, growing toward the edges and with every impact
    float ca = (0.0012 + 0.008 * Aberration) * Intensity * r2 * 4.0;
    vec3 col;
    col.r = texture(DiffuseSampler, uv + d * ca).r;
    col.g = texture(DiffuseSampler, uv).g;
    col.b = texture(DiffuseSampler, uv - d * ca).b;

    // bloom: the bright parts, gathered from two rings around this pixel
    int taps = Quality > 1.5 ? 10 : 6;
    vec3 bloom = vec3(0.0);
    for (int i = 0; i < 10; i++) {
        if (i >= taps) break;
        float a = float(i) * 6.2831853 / float(taps) + 0.3;
        vec2 o = vec2(cos(a), sin(a)) * oneTexel;
        bloom += bright(uv + o * 5.0) + bright(uv + o * 13.0) * 0.7;
    }
    bloom /= float(taps) * 1.7;

    // anamorphic streak: bright pixels smeared sideways, warm gold
    int steps = Quality > 1.5 ? 10 : 6;
    vec3 streak = vec3(0.0);
    for (int i = 1; i <= 10; i++) {
        if (i > steps) break;
        float w = 1.0 - float(i) / float(steps + 1);
        vec2 o = vec2(oneTexel.x * float(i) * 11.0, 0.0);
        streak += (bright(uv + o) + bright(uv - o)) * w * w;
    }
    streak *= 0.12 * vec3(1.0, 0.94, 0.82);

    // night: everything that isn't light sinks into a deep blue dark, the Gate's light stays
    float l0 = luma(col);
    col *= mix(vec3(1.0), mix(vec3(0.22, 0.26, 0.40), vec3(1.0), smoothstep(0.42, 0.92, l0)), clamp(Night, 0.0, 1.0));

    vec3 c = col + (bloom * 1.15 + streak) * Intensity;

    // grade: cool shadows, white-gold highlights, a touch more contrast and colour
    float l = luma(c);
    vec3 graded = c * mix(vec3(0.88, 0.96, 1.10), vec3(1.07, 1.01, 0.92), smoothstep(0.12, 0.85, l));
    float gl = luma(graded);
    graded = mix(vec3(gl), graded, 1.15);
    graded = (graded - 0.5) * 1.1 + 0.5;
    c = mix(c, max(graded, 0.0), Intensity);

    // vignette
    float vig = smoothstep(0.98, 0.22, sqrt(r2) * 1.3);
    c *= mix(1.0, vig, 0.6 * Intensity);

    // film grain
    float g = hash(uv * InSize + fract(Time * 13.37) * 97.0) - 0.5;
    c += g * 0.04 * Intensity;

    // impact flash, white-gold
    c = mix(c, vec3(1.0, 0.98, 0.93), clamp(Flash, 0.0, 1.0));

    // ink: the frame inverts to stark black and white for an instant (an anime impact frame)
    float il = luma(c);
    vec3 ink = mix(vec3(1.0, 0.99, 0.96), vec3(0.02, 0.02, 0.03), smoothstep(0.38, 0.52, il));
    // Ink 2: the negative (white on black)
    if (Ink > 1.5) ink = vec3(1.0, 0.99, 0.96) + vec3(0.02, 0.02, 0.03) - ink;
    c = mix(c, ink, clamp(Ink, 0.0, 1.0));

    fragColor = vec4(c, 1.0);
}

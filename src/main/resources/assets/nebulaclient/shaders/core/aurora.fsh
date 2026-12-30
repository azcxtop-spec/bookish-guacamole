#version 150

in vec2 uv;
in vec4 tint;

uniform float Time;
uniform float Style;
uniform float PrevStyle;
uniform float Blend;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

// gładki szum i jego warstwy
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p;
        a *= 0.5;
    }
    return v;
}

// jasność tła w punkcie p dla wybranego motywu
float scene(int style, vec2 p) {
    float g = 0.0;
    if (style == 0) { // Nebula: wstęgi zorzy
        for (int i = 0; i < 3; i++) {
            float f = float(i);
            float wave = 0.3 + 0.22 * f
                    + 0.09 * sin(p.x * (4.0 + f * 1.7) + Time * (0.6 + 0.2 * f) + f * 2.0)
                    + 0.05 * sin(p.x * 11.0 - Time * 0.9 + f);
            float d = p.y - wave;
            g += exp(-d * d * (d < 0.0 ? 60.0 : 400.0)) * (0.55 - 0.1 * f);
        }
    } else if (style == 1) { // Midnight: migające gwiazdy i spadająca gwiazda
        vec2 grid = p * vec2(48.0, 27.0);
        vec2 cell = floor(grid);
        float seed = hash(cell);
        if (seed > 0.93) {
            float d = length(fract(grid) - 0.5);
            g += smoothstep(0.28, 0.0, d) * (0.6 + 0.4 * sin(Time * 2.0 + seed * 60.0));
        }
        float t = fract(Time * 0.22);
        vec2 rel = p - vec2(1.1 - t * 1.4, t * 0.7);
        float along = dot(rel, normalize(vec2(2.0, -1.0)));
        float across = dot(rel, normalize(vec2(1.0, 2.0)));
        if (along > 0.0) g += exp(-across * across * 90000.0) * exp(-along * 14.0);
        g += 0.25 * exp(-pow(p.y - 0.15, 2.0) * 9.0);
    } else if (style == 2) { // Ocean: światło pod wodą
        vec2 q = p * vec2(1.78, 1.0) * 5.0;
        for (int i = 1; i < 4; i++) {
            float f = float(i);
            q += vec2(sin(q.y * 1.3 + Time * 0.5 + f), cos(q.x * 1.1 - Time * 0.4 + f * 2.0)) * 0.6 / f;
        }
        float net = 1.0 - abs(sin(q.x) * sin(q.y));
        g += pow(net, 7.0) * 0.45 * (1.0 - 0.5 * p.y);
        float ray = noise(vec2((p.x - p.y * 0.35) * 14.0, Time * 0.35));
        g += pow(ray, 3.0) * 0.6 * (1.0 - p.y);
        g += 0.18 * (1.0 - p.y);
    } else if (style == 3) { // Emerald: świetliki
        for (int i = 0; i < 28; i++) {
            float f = float(i);
            vec2 c = vec2(hash(vec2(f, 1.0)), hash(vec2(f, 2.0)));
            c += 0.05 * vec2(sin(Time * 0.7 + f), cos(Time * 0.5 + f * 1.3));
            vec2 d = (p - c) * vec2(1.78, 1.0);
            g += 0.00009 / (dot(d, d) + 0.00012) * (0.6 + 0.4 * sin(Time * 2.0 + f * 3.0));
        }
        g += 0.3 * smoothstep(0.5, 1.0, p.y);
    } else if (style == 4) { // Sunset: miękkie chmury podświetlone od dołu
        vec2 q = p * vec2(2.6, 7.0);
        float a = fbm(q + vec2(Time * 0.08, 0.0));
        float b = fbm(q * 1.7 + vec2(-Time * 0.12, 3.0));
        g += smoothstep(0.42, 0.78, a) * (0.25 + 0.7 * p.y);
        g += smoothstep(0.5, 0.82, b) * 0.35 * p.y;
        g += 0.55 * pow(p.y, 3.0);
    } else { // Crimson: płynący dym
        vec2 q = p * vec2(1.78, 1.0) * 2.4;
        vec2 warp = vec2(fbm(q + Time * 0.07), fbm(q + vec2(4.0, 1.5) - Time * 0.09));
        float smoke = fbm(q + warp * 2.6);
        g += pow(smoothstep(0.28, 0.8, smoke), 1.6);
        g += 0.3 * pow(1.0 - abs(smoke - 0.5) * 2.0, 12.0);
    }
    return clamp(g, 0.0, 1.0);
}

void main() {
    // przy zmianie motywu nowa scena przenika starą
    float glow = scene(int(Style + 0.5), uv);
    if (Blend < 1.0) glow = mix(scene(int(PrevStyle + 0.5), uv), glow, Blend);
    vec3 color = mix(vec3(0.02, 0.02, 0.05), tint.rgb, glow);
    fragColor = vec4(color, (0.45 + 0.4 * glow) * tint.a);
}

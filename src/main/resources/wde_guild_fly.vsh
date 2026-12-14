// QTree bitmap-glyph shader helper. Marked glyphs restore texture color and apply
// optional screen-space animation offsets; normal text is left untouched.
uniform sampler2D Sampler0;

vec4 qtree_fly(vec2 uv, vec4 col) {
    ivec2 sz = textureSize(Sampler0, 0);
    vec2 at = uv * vec2(sz);
    ivec2 p = ivec2(round(at));
    vec2 d = at - vec2(p);
    if (abs(d.x) < 0.001 || abs(d.y) < 0.001) return vec4(0.0);
    ivec2 c = ivec2(d.x < 0.0 ? 1 : 0, d.y < 0.0 ? 1 : 0);
    ivec2 q = p - c;
    if (any(lessThan(q, ivec2(0))) || any(greaterThanEqual(q, sz))) return vec4(0.0);
    ivec4 m = ivec4(round(texelFetch(Sampler0, q, 0) * 255.0));
    if (m.a != 20 || m.r != 170 || m.g != 85 || m.b < 1) return vec4(0.0);
    ivec3 k = ivec3(round(col.rgb * 255.0));
    int mode = (k.r >> 7) | ((k.g >> 7) << 1);
    if (mode == 0) return vec4(0.0, 0.0, 1.0, 1.0);
    vec2 dv = vec2((k.r & 127) - 64, (k.g & 127) - 64) * 8.0;
    float el = mod(GameTime * 24000.0 - float(k.b), 256.0);
    bool early = el > 160.0;
    float t = early ? 0.0 : clamp(el / float(m.b), 0.0, 1.0);
    if (mode == 1) {
        float e = 1.0 - pow(1.0 - t, 3.0);
        return vec4(dv * (1.0 - e), 1.0, early ? 0.0 : 1.0);
    }
    if (mode == 2) {
        float e = t * t, a = 1.0 - t;
        return vec4(dv * e, 1.0, a * a * a);
    }
    return vec4(0.0, 0.0, 1.0, t);
}

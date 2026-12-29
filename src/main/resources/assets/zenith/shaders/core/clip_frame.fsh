#version 330

// Shrinks the finished frame and packs it as NV12, four bytes to a pixel, so little has to leave the graphics card.
uniform sampler2D InSampler;

layout(std140) uniform ClipInfo {
    vec4 Size;  // video width and height
    vec4 Place; // where the game sits in the video, as offset and scale
};

out vec4 fragColor;

vec3 at(vec2 video) {
    vec2 uv = (video / Size.xy - Place.xy) * Place.zw;
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) return vec3(0.0);
    return texture(InSampler, vec2(uv.x, 1.0 - uv.y)).rgb;
}

float luma(vec2 video) {
    return (16.0 + 219.0 * dot(at(video), vec3(0.2126, 0.7152, 0.0722))) / 255.0;
}

vec2 chroma(vec2 video) {
    vec3 c = at(video);
    float y = dot(c, vec3(0.2126, 0.7152, 0.0722));
    return (128.0 + 224.0 * vec2((c.b - y) / 1.8556, (c.r - y) / 1.5748)) / 255.0;
}

void main() {
    vec2 p = floor(gl_FragCoord.xy);
    if (p.y < Size.y) {
        float x = p.x * 4.0 + 0.5, y = p.y + 0.5;
        fragColor = vec4(luma(vec2(x, y)), luma(vec2(x + 1.0, y)), luma(vec2(x + 2.0, y)), luma(vec2(x + 3.0, y)));
    } else {
        float x = p.x * 4.0 + 1.0, y = (p.y - Size.y) * 2.0 + 1.0;
        fragColor = vec4(chroma(vec2(x, y)), chroma(vec2(x + 2.0, y)));
    }
}

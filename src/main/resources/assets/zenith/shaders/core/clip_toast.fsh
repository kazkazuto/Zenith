#version 330

uniform sampler2D InSampler;

layout(std140) uniform ClipInfo {
    vec4 Size;  // unused, screen size
    vec4 Place; // left, bottom, opacity
};

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(InSampler, 0);
    ivec2 p = ivec2(gl_FragCoord.xy - Place.xy);
    if (p.x < 0 || p.y < 0 || p.x >= size.x || p.y >= size.y) discard;
    vec4 c = texelFetch(InSampler, ivec2(p.x, size.y - 1 - p.y), 0);
    fragColor = vec4(c.rgb, c.a * Place.z);
}

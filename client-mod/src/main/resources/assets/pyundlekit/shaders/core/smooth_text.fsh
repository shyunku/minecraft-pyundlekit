#version 330
#extension GL_ARB_separate_shader_objects : require

// GUI text of the mod's ttf fonts. The glyph sheet holds anti-aliasing coverage: it becomes the
// alpha only (not also the color, which would darken the edges a second time under alpha
// blending), and faint edge pixels are kept instead of being cut off at 10%.

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

void main() {
    // a little more weight at the edges, like browsers blend text (gamma/contrast boost)
    float coverage = pow(texture(Sampler0, texCoord0).r, 0.75);
    vec4 color = vec4(1.0, 1.0, 1.0, coverage) * vertexColor * ColorModulator;
    if (color.a < 0.004) {
        discard;
    }
    fragColor = color;
}

#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    // Full-resolution sampling nearby, followed by a soft transition to anisotropic filtering.
    vec4 color;
    if (vertexColor.a > 0.999) color = textureLod(Sampler0, texCoord0, 0.0);
    else {
        color = texture(Sampler0, texCoord0);
        if (vertexColor.a > 0.001)
            color = mix(color, textureLod(Sampler0, texCoord0, 0.0), smoothstep(0.,1.,vertexColor.a));
    }

    vec3 controls = floor(vertexColor.rgb * 255.0 + 0.5);
    float gain = (controls.r + 256.0 * controls.g) * .01;
    float contrast = controls.b * .01;
    vec3 mid = vec3(.21763764);
    color.rgb = clamp(((color.rgb - mid) * contrast + mid) * gain, 0.0, 1.0);
    color *= ColorModulator;
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}

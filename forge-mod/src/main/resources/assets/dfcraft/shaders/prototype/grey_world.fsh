#version 150

uniform sampler2D Scene;
// 0 = original scene, 1 = full effect. Smoothed by the caller.
uniform float Intensity;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 scene = texture(Scene, texCoord);
    float amount = clamp(Intensity, 0.0, 1.0);
    float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));

    // Keep outlines legible: low contrast rather than crushing black levels.
    float muted = clamp((luminance - 0.5) * 0.82 + 0.46, 0.0, 1.0);
    vec3 grey = vec3(muted * 0.98, muted, muted * 1.02);
    vec2 offset = texCoord - vec2(0.5);
    float edge = smoothstep(0.32, 0.72, length(offset));
    grey *= 1.0 - 0.12 * edge;

    fragColor = vec4(mix(scene.rgb, grey, amount), scene.a);
}

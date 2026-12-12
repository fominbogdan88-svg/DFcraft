#version 150
uniform sampler2D DiffuseSampler;
uniform float Intensity;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec4 scene = texture(DiffuseSampler, texCoord);
    float lum = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 vivid = clamp(vec3(lum) + (scene.rgb - vec3(lum)) * 2.0, 0.0, 1.0);
    vivid = clamp((vivid - 0.5) * 1.15 + 0.56, 0.0, 1.0);
    fragColor = vec4(mix(scene.rgb, vivid, clamp(Intensity, 0.0, 1.0)), scene.a);
}

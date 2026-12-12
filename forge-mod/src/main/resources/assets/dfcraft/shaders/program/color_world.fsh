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
    vec3 rainbow = 0.5 + 0.5 * cos(6.28318 * (texCoord.x * 0.8 + texCoord.y * 0.35 + vec3(0.0, 0.333, 0.667)));
    vivid = clamp(vivid * 0.82 + rainbow * lum * 0.45, 0.0, 1.0);
    // Lift dark shadows to add a night-vision-like brightness while the vivid filter is active.
    vec3 nightVision = clamp(sqrt(vivid) * 0.9 + vec3(0.07), 0.0, 1.0);
    vivid = mix(vivid, nightVision, 0.7);
    fragColor = vec4(mix(scene.rgb, vivid, clamp(Intensity, 0.0, 1.0)), scene.a);
}

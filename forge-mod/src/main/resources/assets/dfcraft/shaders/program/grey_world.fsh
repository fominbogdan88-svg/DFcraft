#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepthSampler;
uniform float Intensity;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 scene = texture(DiffuseSampler, texCoord);
    float depth = texture(DiffuseDepthSampler, texCoord).r;
    float amount = clamp(Intensity, 0.0, 1.0);
    float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 grey = vec3(luminance);

    // The main target's far-plane pixels are the sky. Keep them untouched so
    // night-sky colours and brightness are not crushed by the world filter.
    float sky = step(0.99999, depth);
    float worldAmount = amount * (1.0 - sky);
    fragColor = vec4(mix(scene.rgb, grey, worldAmount), scene.a);
}

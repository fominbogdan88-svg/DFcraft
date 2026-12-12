#version 150

// Full-screen quad: Position is in clip space; UV0 spans [0, 1].
in vec2 Position;
in vec2 UV0;
out vec2 texCoord;

void main() {
    texCoord = UV0;
    gl_Position = vec4(Position, 0.0, 1.0);
}

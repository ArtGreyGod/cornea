#version 410 core

layout(location = 0) in vec4 iris_ffVertex;

uniform mat4 iris_ffModelViewProjectionMatrix;

void main() {
    gl_Position = iris_ffModelViewProjectionMatrix * iris_ffVertex;
}

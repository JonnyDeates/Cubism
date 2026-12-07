#version 150

#moj_import <fog.glsl>

// A cloud layer of one face, set by CubeClouds. Position is the vertex from the corner of the grid of the layer, in
// the frame of its face, and Color holds the shade of the side of the cell.
in vec3 Position;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform int FogShape;
// The corner of the grid from the camera, in the frame of the face.
uniform vec3 CloudOffset;
// The camera from the middle of the cube, in the frame of the face.
uniform vec3 CameraInFace;
// Columns 0-2 turn the frame of the face into the cube frame, and column 3 is the direction toward the sun.
uniform mat4 ToCube;
// z how far the camera is into orbit, w half the size of the rounded core.
uniform vec4 CubeParams;

out float vertexDistance;
out vec4 vertexColor;
// The position from the middle of the cube, in the frame of the face, to cut the layer at the wedge of its face.
out vec3 cubeClip;

void main() {
    vec3 pos = Position + CloudOffset;
    vec4 viewPos = ModelViewMat * vec4(pos, 1.0);
    gl_Position = ProjMat * viewPos;

    cubeClip = pos + CameraInFace;
    vertexDistance = fog_distance(viewPos.xyz, FogShape);
    vertexColor = Color * ColorModulator;
    // From orbit: the day and night of the cloud follow the sun at its place on the rounded cube.
    if (CubeParams.z > 0.0) {
        vec3 cube = mat3(ToCube) * cubeClip;
        vec3 normal = normalize(cube - clamp(cube, -CubeParams.w, CubeParams.w));
        float day = smoothstep(-0.15, 0.35, dot(normal, ToCube[3].xyz));
        vec3 lit = Color.rgb * mix(vec3(0.08, 0.09, 0.13), vec3(1.0), day);
        vertexColor.rgb = mix(vertexColor.rgb, lit, CubeParams.z);
    }
}

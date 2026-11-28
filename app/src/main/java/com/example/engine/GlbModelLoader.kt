package com.example.engine

import android.content.res.AssetManager
import android.opengl.GLES20
import org.json.JSONObject
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Spec-compliant binary glTF 2.0 (.glb) skeletal model loader.
 * Parses standard GLB headers, JSON + BIN chunks, meshes, skinning joints/weights,
 * bone hierarchy, and inverse bind matrices into GPU VBO/IBO buffers.
 */
object GlbModelLoader {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    data class BoneRest(
        val index: Int,
        val name: String,
        val parentIndex: Int,
        val tx: Float,
        val ty: Float,
        val tz: Float,
        val inverseBindMatrix: FloatArray // 16 floats column-major
    )

    data class SkinnedModelData(
        val interleavedVertices: FloatArray, // 16 floats per vertex: pos(3), norm(3), uv(2), joints(4), weights(4)
        val indices: ShortArray,
        val bones: List<BoneRest>,
        val vertexCount: Int,
        val triangleCount: Int
    )

    class GpuSkinnedMesh(
        val data: SkinnedModelData,
        val vboId: Int,
        val iboId: Int
    ) {
        val indexCount: Int get() = data.indices.size
    }

    fun loadFromAssets(assets: AssetManager, assetPath: String): SkinnedModelData {
        return assets.open(assetPath).use { parseGlb(it) }
    }

    fun parseGlb(input: InputStream): SkinnedModelData {
        val allBytes = input.readBytes()
        return parseGlb(allBytes)
    }

    fun parseGlb(bytes: ByteArray): SkinnedModelData {
        require(bytes.size >= 20) { "Invalid GLB: file too small" }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val magic = bb.int
        val version = bb.int
        bb.int // total length
        require(magic == GLB_MAGIC) { "Invalid GLB magic header" }
        require(version == 2) { "Unsupported glTF version: $version" }

        var jsonText: String? = null
        var binOffset = -1
        var binLength = 0

        while (bb.remaining() >= 8) {
            val chunkLen = bb.int
            val chunkType = bb.int
            val dataStart = bb.position()
            when (chunkType) {
                CHUNK_JSON -> {
                    jsonText = String(bytes, dataStart, chunkLen, Charsets.UTF_8)
                }
                CHUNK_BIN -> {
                    binOffset = dataStart
                    binLength = chunkLen
                }
            }
            bb.position(dataStart + chunkLen)
        }

        val root = JSONObject(requireNotNull(jsonText) { "Missing JSON chunk in GLB" })
        require(binOffset >= 0 && binLength > 0) { "Missing BIN chunk in GLB" }

        val accessors = root.getJSONArray("accessors")
        val bufferViews = root.getJSONArray("bufferViews")
        val nodes = root.getJSONArray("nodes")
        val meshes = root.getJSONArray("meshes")
        val primitive = meshes.getJSONObject(0).getJSONArray("primitives").getJSONObject(0)
        val attrs = primitive.getJSONObject("attributes")

        fun readFloats(accessorIdx: Int, componentsPerElement: Int): FloatArray {
            val acc = accessors.getJSONObject(accessorIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val offset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val stride = bv.optInt("byteStride", componentsPerElement * 4)
            val out = FloatArray(count * componentsPerElement)
            val view = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                val base = offset + i * stride
                for (c in 0 until componentsPerElement) {
                    out[i * componentsPerElement + c] = view.getFloat(base + c * 4)
                }
            }
            return out
        }

        fun readJointsAsFloats(accessorIdx: Int): FloatArray {
            val acc = accessors.getJSONObject(accessorIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val compType = acc.getInt("componentType") // 5121 = UNSIGNED_BYTE, 5123 = UNSIGNED_SHORT
            val offset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val elemSize = if (compType == 5123) 2 else 1
            val stride = bv.optInt("byteStride", 4 * elemSize)
            val out = FloatArray(count * 4)
            val view = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                val base = offset + i * stride
                for (c in 0 until 4) {
                    val v = if (compType == 5123) {
                        view.getShort(base + c * 2).toInt() and 0xFFFF
                    } else {
                        bytes[base + c].toInt() and 0xFF
                    }
                    out[i * 4 + c] = v.toFloat()
                }
            }
            return out
        }

        fun readIndices(accessorIdx: Int): ShortArray {
            val acc = accessors.getJSONObject(accessorIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val compType = acc.getInt("componentType") // 5123 = UNSIGNED_SHORT, 5125 = UNSIGNED_INT
            val offset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = ShortArray(count)
            val view = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                out[i] = if (compType == 5125) {
                    view.getInt(offset + i * 4).toShort()
                } else {
                    view.getShort(offset + i * 2)
                }
            }
            return out
        }

        val positions = readFloats(attrs.getInt("POSITION"), 3)
        val normals = readFloats(attrs.getInt("NORMAL"), 3)
        val uvs = readFloats(attrs.getInt("TEXCOORD_0"), 2)
        val joints = if (attrs.has("JOINTS_0")) readJointsAsFloats(attrs.getInt("JOINTS_0")) else FloatArray((positions.size / 3) * 4)
        val weights = if (attrs.has("WEIGHTS_0")) readFloats(attrs.getInt("WEIGHTS_0"), 4) else FloatArray((positions.size / 3) * 4) { if (it % 4 == 0) 1f else 0f }
        val indices = readIndices(primitive.getInt("indices"))

        val vCount = positions.size / 3
        val interleaved = FloatArray(vCount * 16)
        for (i in 0 until vCount) {
            val dst = i * 16
            interleaved[dst + 0] = positions[i * 3 + 0]
            interleaved[dst + 1] = positions[i * 3 + 1]
            interleaved[dst + 2] = positions[i * 3 + 2]
            interleaved[dst + 3] = normals[i * 3 + 0]
            interleaved[dst + 4] = normals[i * 3 + 1]
            interleaved[dst + 5] = normals[i * 3 + 2]
            interleaved[dst + 6] = uvs[i * 2 + 0]
            interleaved[dst + 7] = uvs[i * 2 + 1]
            interleaved[dst + 8] = joints[i * 4 + 0]
            interleaved[dst + 9] = joints[i * 4 + 1]
            interleaved[dst + 10] = joints[i * 4 + 2]
            interleaved[dst + 11] = joints[i * 4 + 3]
            interleaved[dst + 12] = weights[i * 4 + 0]
            interleaved[dst + 13] = weights[i * 4 + 1]
            interleaved[dst + 14] = weights[i * 4 + 2]
            interleaved[dst + 15] = weights[i * 4 + 3]
        }

        // Parse Skeleton & Inverse Bind Matrices
        val bones = mutableListOf<BoneRest>()
        if (root.has("skins") && root.getJSONArray("skins").length() > 0) {
            val skin = root.getJSONArray("skins").getJSONObject(0)
            val jointNodes = skin.getJSONArray("joints")
            val jointCount = jointNodes.length()
            val ibmAll = readFloats(skin.getInt("inverseBindMatrices"), 16)

            // Map node index -> joint index & parent joint index
            val nodeToJoint = HashMap<Int, Int>(jointCount)
            for (j in 0 until jointCount) {
                nodeToJoint[jointNodes.getInt(j)] = j
            }
            val parentJointOf = IntArray(jointCount) { -1 }
            for (j in 0 until jointCount) {
                val nodeObj = nodes.getJSONObject(jointNodes.getInt(j))
                val children = nodeObj.optJSONArray("children") ?: continue
                for (c in 0 until children.length()) {
                    val childJoint = nodeToJoint[children.getInt(c)]
                    if (childJoint != null) parentJointOf[childJoint] = j
                }
            }

            for (j in 0 until jointCount) {
                val nodeObj = nodes.getJSONObject(jointNodes.getInt(j))
                val tArr = nodeObj.optJSONArray("translation")
                val tx = tArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
                val ty = tArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
                val tz = tArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
                val ibm = FloatArray(16)
                System.arraycopy(ibmAll, j * 16, ibm, 0, 16)
                bones.add(
                    BoneRest(
                        index = j,
                        name = nodeObj.optString("name", "Bone_$j"),
                        parentIndex = parentJointOf[j],
                        tx = tx,
                        ty = ty,
                        tz = tz,
                        inverseBindMatrix = ibm
                    )
                )
            }
        }

        return SkinnedModelData(
            interleavedVertices = interleaved,
            indices = indices,
            bones = bones,
            vertexCount = vCount,
            triangleCount = indices.size / 3
        )
    }

    fun uploadToGpu(model: SkinnedModelData): GpuSkinnedMesh {
        val buffers = IntArray(2)
        GLES20.glGenBuffers(2, buffers, 0)
        val vbo = buffers[0]
        val ibo = buffers[1]

        val vb: FloatBuffer = ByteBuffer.allocateDirect(model.interleavedVertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(model.interleavedVertices); position(0) }

        val ib: ShortBuffer = ByteBuffer.allocateDirect(model.indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply { put(model.indices); position(0) }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, model.interleavedVertices.size * 4, vb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, model.indices.size * 2, ib, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        return GpuSkinnedMesh(model, vbo, ibo)
    }
}

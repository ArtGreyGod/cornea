package net.coderbot.iris.compat.sodium.impl.vertex_format.entity_xhfp;

import dev.cornea.pupil.client.model.vertex.buffer.VertexBufferView;
import dev.cornea.pupil.client.model.vertex.buffer.VertexBufferWriterUnsafe;
import dev.cornea.pupil.client.model.vertex.formats.glyph.GlyphVertexSink;
import dev.cornea.pupil.client.model.vertex.formats.quad.QuadVertexSink;
import dev.cornea.pupil.client.util.Norm3b;
import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.vertices.IrisVertexFormats;
import net.coderbot.iris.vertices.NormI8;
import net.coderbot.iris.vertices.NormalHelper;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.lwjgl.system.MemoryUtil;

public class EntityVertexBufferWriterUnsafe extends VertexBufferWriterUnsafe implements QuadVertexSink, GlyphVertexSink {
	private static final int STRIDE = IrisVertexFormats.ENTITY.getVertexSize();

	private float px0, py0, pz0, pu0, pv0;
	private float px1, py1, pz1, pu1, pv1;
	private float px2, py2, pz2, pu2, pv2;
	private float px3, py3, pz3, pu3, pv3;

	private int vertexCount;

	public EntityVertexBufferWriterUnsafe(VertexBufferView backingBuffer) {
		super(backingBuffer, ExtendedQuadVertexType.INSTANCE);
	}

	@Override
	public void writeQuad(float x, float y, float z, int color, float u, float v, int light, int overlay, int normal) {
		long i = this.writePointer;

		switch (vertexCount) {
			case 0:
				px0 = x; py0 = y; pz0 = z; pu0 = u; pv0 = v;
				break;
			case 1:
				px1 = x; py1 = y; pz1 = z; pu1 = u; pv1 = v;
				break;
			case 2:
				px2 = x; py2 = y; pz2 = z; pu2 = u; pv2 = v;
				break;
			default:
				px3 = x; py3 = y; pz3 = z; pu3 = u; pv3 = v;
				break;
		}
		vertexCount++;

		MemoryUtil.memPutFloat(i, x);
		MemoryUtil.memPutFloat(i + 4, y);
		MemoryUtil.memPutFloat(i + 8, z);
		MemoryUtil.memPutInt(i + 12, color);
		MemoryUtil.memPutFloat(i + 16, u);
		MemoryUtil.memPutFloat(i + 20, v);
		MemoryUtil.memPutInt(i + 24, overlay);
		MemoryUtil.memPutInt(i + 28, light);
		MemoryUtil.memPutShort(i + 36, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedEntity());
		MemoryUtil.memPutShort(i + 38, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedBlockEntity());
		MemoryUtil.memPutShort(i + 40, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedItem());

		if (vertexCount == 4) {
			this.endQuad(normal);
		}

		this.advance();
	}

	@Override
	public void writeGlyph(float x, float y, float z, int color, float u, float v, int light) {
		writeQuad(x, y, z, color, u, v, light, OverlayTexture.NO_OVERLAY, 0);
	}

	private void endQuad(int normal) {
		this.vertexCount = 0;

		long i = this.writePointer;

		float midU = (pu0 + pu1 + pu2 + pu3) * 0.25f;
		float midV = (pv0 + pv1 + pv2 + pv3) * 0.25f;

		float normalX, normalY, normalZ;

		if (normal == 0) {
			float dx0 = px2 - px0;
			float dy0 = py2 - py0;
			float dz0 = pz2 - pz0;
			float dx1 = px3 - px1;
			float dy1 = py3 - py1;
			float dz1 = pz3 - pz1;

			normalX = dy0 * dz1 - dz0 * dy1;
			normalY = dz0 * dx1 - dx0 * dz1;
			normalZ = dx0 * dy1 - dy0 * dx1;

			float len = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
			if (len != 0.0f) {
				normalX /= len;
				normalY /= len;
				normalZ /= len;
			}

			normal = NormalHelper.packNormal(normalX, normalY, normalZ, 0.0F);
		} else {
			normalX = Norm3b.unpackX(normal);
			normalY = Norm3b.unpackY(normal);
			normalZ = Norm3b.unpackZ(normal);
		}

		WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
		int tangent = (pipeline != null && !pipeline.needsEntityTangents())
				? 0
				: computeTangentFromCached(normalX, normalY, normalZ);

		for (long vertex = 0; vertex < 4; vertex++) {
			long base = i - STRIDE * vertex;
			MemoryUtil.memPutFloat(base + 42, midU);
			MemoryUtil.memPutFloat(base + 46, midV);
			MemoryUtil.memPutInt(base + 32, normal);
			MemoryUtil.memPutInt(base + 50, tangent);
		}
	}

	private int computeTangentFromCached(float normalX, float normalY, float normalZ) {
		float edge1x = px1 - px0;
		float edge1y = py1 - py0;
		float edge1z = pz1 - pz0;

		float edge2x = px2 - px0;
		float edge2y = py2 - py0;
		float edge2z = pz2 - pz0;

		float deltaU1 = pu1 - pu0;
		float deltaV1 = pv1 - pv0;
		float deltaU2 = pu2 - pu0;
		float deltaV2 = pv2 - pv0;

		float fdenom = deltaU1 * deltaV2 - deltaU2 * deltaV1;
		float f = fdenom == 0.0f ? 1.0f : 1.0f / fdenom;

		float tangentx = f * (deltaV2 * edge1x - deltaV1 * edge2x);
		float tangenty = f * (deltaV2 * edge1y - deltaV1 * edge2y);
		float tangentz = f * (deltaV2 * edge1z - deltaV1 * edge2z);
		float tLenSq = tangentx * tangentx + tangenty * tangenty + tangentz * tangentz;
		float tcoeff = tLenSq == 0.0f ? 1.0f : (float) (1.0 / Math.sqrt(tLenSq));
		tangentx *= tcoeff;
		tangenty *= tcoeff;
		tangentz *= tcoeff;

		float bitangentx = f * (-deltaU2 * edge1x + deltaU1 * edge2x);
		float bitangenty = f * (-deltaU2 * edge1y + deltaU1 * edge2y);
		float bitangentz = f * (-deltaU2 * edge1z + deltaU1 * edge2z);

		float pbitangentx = tangenty * normalZ - tangentz * normalY;
		float pbitangenty = tangentz * normalX - tangentx * normalZ;
		float pbitangentz = tangentx * normalY - tangenty * normalX;

		float dot = bitangentx * pbitangentx + bitangenty * pbitangenty + bitangentz * pbitangentz;
		return NormI8.pack(tangentx, tangenty, tangentz, dot < 0.0f ? -1.0f : 1.0f);
	}
}

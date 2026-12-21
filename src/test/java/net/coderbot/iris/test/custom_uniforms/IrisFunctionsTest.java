package net.coderbot.iris.test.custom_uniforms;

import kroppeb.stareval.element.ExpressionElement;
import kroppeb.stareval.exception.ParseException;
import kroppeb.stareval.expression.ConstantExpression;
import kroppeb.stareval.expression.Expression;
import kroppeb.stareval.function.FunctionContext;
import kroppeb.stareval.function.FunctionReturn;
import kroppeb.stareval.function.Type;
import kroppeb.stareval.parser.Parser;
import kroppeb.stareval.resolver.ExpressionResolver;
import net.coderbot.iris.gl.uniform.UniformUpdateFrequency;
import net.coderbot.iris.parsing.IrisFunctions;
import net.coderbot.iris.parsing.IrisOptions;
import net.coderbot.iris.parsing.VectorType;
import net.coderbot.iris.uniforms.custom.CustomUniformFixedInputUniformsHolder;
import net.coderbot.iris.uniforms.custom.cached.CachedUniform;
import net.coderbot.iris.vendored.joml.Vector2f;
import net.coderbot.iris.vendored.joml.Vector3f;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public class IrisFunctionsTest {
	@Test
	@Disabled("Upstream Iris 1.5.2 has no implicit int to bool cast either")
	void testIf() throws ParseException {
		trivialTest(Type.Boolean, "if(1, 1, 0)", result -> {
			Assertions.assertTrue(result.booleanReturn);
		});
	}

	@Test
	void testIfTF() throws ParseException {
		trivialTest(Type.Boolean, "if(true, true, false)", result -> {
			Assertions.assertTrue(result.booleanReturn);
		});
	}

	@Test
	void testAdd() throws ParseException {
		trivialTest(Type.Int, "1 + 1", result -> {
			Assertions.assertEquals(result.intReturn, 2);
		});
	}

	@Test
	@Disabled("Upstream Iris 1.5.2 has no implicit int to bool cast either")
	void testAnd() throws ParseException {
		trivialTest(Type.Boolean, "1 && 0", result -> {
			Assertions.assertFalse(result.booleanReturn);
		});
	}

	@Test
	void testAndTF() throws ParseException {
		trivialTest(Type.Boolean, "true && false", result -> {
			Assertions.assertFalse(result.booleanReturn);
		});
	}

	@Test
	void testVarargMinMax() throws ParseException {
		trivialTest(Type.Int, "min(5, 3, 1)", result -> Assertions.assertEquals(1, result.intReturn));
		trivialTest(Type.Int, "min(5, 4, 3, 2)", result -> Assertions.assertEquals(2, result.intReturn));
		trivialTest(Type.Float, "min(5.0, 3.0, 1.0)", result -> Assertions.assertEquals(1.0f, result.floatReturn));
		trivialTest(Type.Float, "min(5.0, 4.0, 3.0, 2.0)", result -> Assertions.assertEquals(2.0f, result.floatReturn));
		trivialTest(Type.Int, "max(1, 3, 5)", result -> Assertions.assertEquals(5, result.intReturn));
		trivialTest(Type.Int, "max(1, 2, 3, 5)", result -> Assertions.assertEquals(5, result.intReturn));
		trivialTest(Type.Float, "max(1.0, 3.0, 5.0)", result -> Assertions.assertEquals(5.0f, result.floatReturn));
		trivialTest(Type.Float, "max(1.0, 2.0, 3.0, 5.0)", result -> Assertions.assertEquals(5.0f, result.floatReturn));
	}

	@Test
	void testVarargIfBranchesAndLazyElse() throws ParseException {
		trivialTest(Type.Int, "if(false, 1, true, 2, 3)", result -> Assertions.assertEquals(2, result.intReturn));
		trivialTest(Type.Int, "if(false, 1, false, 2, 3)", result -> Assertions.assertEquals(3, result.intReturn));
		trivialTest(VectorType.VEC2, "if(false, vec2(1.0, 2.0), true, vec2(3.0, 4.0), vec2(5.0, 6.0))", result -> {
			Assertions.assertEquals(new Vector2f(3.0f, 4.0f), result.objectReturn);
		});
		trivialTest(VectorType.VEC2, "if(false, vec2(1.0, 2.0), false, vec2(3.0, 4.0), vec2(5.0, 6.0))", result -> {
			Assertions.assertEquals(new Vector2f(5.0f, 6.0f), result.objectReturn);
		});

		AtomicInteger elseCalls = new AtomicInteger();
		ExpressionElement element = Parser.parse("if(cond1, 1, cond2, 2, elseVal)", IrisOptions.options);
		ExpressionResolver resolver = new ExpressionResolver(IrisFunctions.functions, name -> {
			if (name.equals("cond1") || name.equals("cond2")) {
				return Type.Boolean;
			} else if (name.equals("elseVal")) {
				return Type.Int;
			}
			return null;
		}, true);
		Expression expression = resolver.resolveExpression(Type.Int, element);
		FunctionReturn functionReturn = new FunctionReturn();

		expression.evaluateTo(varargIfContext(false, true, elseCalls), functionReturn);
		Assertions.assertEquals(2, functionReturn.intReturn);
		Assertions.assertEquals(0, elseCalls.get());

		expression.evaluateTo(varargIfContext(false, false, elseCalls), functionReturn);
		Assertions.assertEquals(3, functionReturn.intReturn);
		Assertions.assertEquals(1, elseCalls.get());
	}

	@Test
	void testVectorNoAliasing() throws ParseException {
		trivialTest(VectorType.VEC2, "(vec2(1.0, 2.0) + vec2(3.0, 4.0)) + (vec2(10.0, 20.0) + vec2(30.0, 40.0))", result -> {
			Assertions.assertEquals(new Vector2f(44.0f, 66.0f), result.objectReturn);
		});
		trivialTest(VectorType.VEC3, "(vec3(1.0, 2.0, 3.0) + vec3(4.0, 5.0, 6.0)) + (vec3(10.0, 20.0, 30.0) + vec3(40.0, 50.0, 60.0))", result -> {
			Assertions.assertEquals(new Vector3f(55.0f, 77.0f, 99.0f), result.objectReturn);
		});
		trivialTest(VectorType.VEC2, "(-vec2(1.0, 2.0)) + (-vec2(10.0, 20.0))", result -> {
			Assertions.assertEquals(new Vector2f(-11.0f, -22.0f), result.objectReturn);
		});
		trivialTest(VectorType.VEC2, "clamp(vec2(5.0, 5.0), clamp(vec2(2.0, 3.0), vec2(0.0, 0.0), vec2(10.0, 10.0)), vec2(1.0, 1.0))", result -> {
			Assertions.assertEquals(new Vector2f(2.0f, 3.0f), result.objectReturn);
		});

		IrisFunctions.beginVectorScope();
		final Object[] firstResult = new Object[1];
		try {
			trivialTest(VectorType.VEC2, "(vec2(1.0, 2.0) + vec2(3.0, 4.0)) + (vec2(10.0, 20.0) + vec2(30.0, 40.0))", result -> {
				firstResult[0] = result.objectReturn;
				Assertions.assertEquals(new Vector2f(44.0f, 66.0f), result.objectReturn);
			});
			trivialTest(VectorType.VEC3, "(vec3(1.0, 2.0, 3.0) + vec3(4.0, 5.0, 6.0)) + (vec3(10.0, 20.0, 30.0) + vec3(40.0, 50.0, 60.0))", result -> {
				Assertions.assertEquals(new Vector3f(55.0f, 77.0f, 99.0f), result.objectReturn);
			});
			trivialTest(VectorType.VEC2, "(-vec2(1.0, 2.0)) + (-vec2(10.0, 20.0))", result -> {
				Assertions.assertEquals(new Vector2f(-11.0f, -22.0f), result.objectReturn);
			});
			trivialTest(VectorType.VEC2, "clamp(vec2(5.0, 5.0), clamp(vec2(2.0, 3.0), vec2(0.0, 0.0), vec2(10.0, 10.0)), vec2(1.0, 1.0))", result -> {
				Assertions.assertEquals(new Vector2f(2.0f, 3.0f), result.objectReturn);
			});
		} finally {
			IrisFunctions.endVectorScope();
		}

		// Confirm a new scope reuses the pooled vector instances rather than allocating new ones.
		IrisFunctions.beginVectorScope();
		try {
			trivialTest(VectorType.VEC2, "(vec2(1.0, 2.0) + vec2(3.0, 4.0)) + (vec2(10.0, 20.0) + vec2(30.0, 40.0))", result -> {
				Assertions.assertSame(firstResult[0], result.objectReturn);
				Assertions.assertEquals(new Vector2f(44.0f, 66.0f), result.objectReturn);
			});
		} finally {
			IrisFunctions.endVectorScope();
		}
	}

	@Test
	void testVectorEquality() throws ParseException {
		trivialTest(Type.Boolean, "vec2(1.0, 2.0) == vec2(1.0, 2.0)", result -> Assertions.assertTrue(result.booleanReturn));
		trivialTest(Type.Boolean, "vec2(1.0, 2.0) == vec2(1.0, 3.0)", result -> Assertions.assertFalse(result.booleanReturn));
		trivialTest(Type.Boolean, "vec2(1.0, 2.0) != vec2(1.0, 3.0)", result -> Assertions.assertTrue(result.booleanReturn));
		trivialTest(Type.Boolean, "vec2(1.0, 2.0) != vec2(1.0, 2.0)", result -> Assertions.assertFalse(result.booleanReturn));
		trivialTest(Type.Boolean, "vec3(1.0, 2.0, 3.0) == vec3(1.0, 2.0, 3.0)", result -> Assertions.assertTrue(result.booleanReturn));
		trivialTest(Type.Boolean, "vec3(1.0, 2.0, 3.0) != vec3(1.0, 2.0, 4.0)", result -> Assertions.assertTrue(result.booleanReturn));
		trivialTest(Type.Boolean, "vec4(1.0, 2.0, 3.0, 4.0) == vec4(1.0, 2.0, 3.0, 4.0)", result -> Assertions.assertTrue(result.booleanReturn));
		trivialTest(Type.Boolean, "vec4(1.0, 2.0, 3.0, 4.0) != vec4(1.0, 2.0, 3.0, 5.0)", result -> Assertions.assertTrue(result.booleanReturn));
		trivialTest(Type.Boolean, "(vec2(1.0, 2.0) + vec2(3.0, 4.0)) == (vec2(10.0, 20.0) + vec2(30.0, 40.0))", result -> Assertions.assertFalse(result.booleanReturn));
	}

	@Test
	void testUniformVanilla3fProducesJomlVec3() throws ParseException {
		CustomUniformFixedInputUniformsHolder.Builder builder = new CustomUniformFixedInputUniformsHolder.Builder();
		builder.uniformVanilla3f(UniformUpdateFrequency.PER_FRAME, "heldColor", () -> new com.mojang.math.Vector3f(1.0f, 2.0f, 3.0f));
		CustomUniformFixedInputUniformsHolder holder = builder.build();
		holder.updateAll();

		Assertions.assertEquals(VectorType.VEC3, holder.getType("heldColor"));
		CachedUniform uniform = holder.getUniform("heldColor");
		FunctionReturn raw = new FunctionReturn();
		uniform.writeTo(raw);
		Assertions.assertInstanceOf(Vector3f.class, raw.objectReturn);
		Assertions.assertEquals(new Vector3f(1.0f, 2.0f, 3.0f), raw.objectReturn);

		ExpressionResolver resolver = new ExpressionResolver(IrisFunctions.functions, holder::getType, true);
		FunctionContext context = new FunctionContext() {
			@Override
			public Expression getVariable(String name) {
				return holder.getUniform(name);
			}

			@Override
			public boolean hasVariable(String name) {
				return holder.containsKey(name);
			}
		};

		FunctionReturn sumReturn = new FunctionReturn();
		Expression sumExpr = resolver.resolveExpression(Type.Float, Parser.parse("heldColor.x + heldColor.y + heldColor.z", IrisOptions.options));
		sumExpr.evaluateTo(context, sumReturn);
		Assertions.assertEquals(6.0f, sumReturn.floatReturn);

		FunctionReturn vecReturn = new FunctionReturn();
		Expression vecExpr = resolver.resolveExpression(VectorType.VEC3, Parser.parse("heldColor + vec3(1.0, 2.0, 3.0)", IrisOptions.options));
		vecExpr.evaluateTo(context, vecReturn);
		Assertions.assertEquals(new Vector3f(2.0f, 4.0f, 6.0f), vecReturn.objectReturn);
	}

	private static FunctionContext varargIfContext(boolean cond1, boolean cond2, AtomicInteger elseCalls) {
		return new FunctionContext() {
			@Override
			public Expression getVariable(String name) {
				if (name.equals("cond1")) {
					return new ConstantExpression(Type.Boolean) {
						@Override
						public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
							functionReturn.booleanReturn = cond1;
						}
					};
				} else if (name.equals("cond2")) {
					return new ConstantExpression(Type.Boolean) {
						@Override
						public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
							functionReturn.booleanReturn = cond2;
						}
					};
				} else if (name.equals("elseVal")) {
					return new ConstantExpression(Type.Int) {
						@Override
						public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
							elseCalls.incrementAndGet();
							functionReturn.intReturn = 3;
						}
					};
				}
				return null;
			}

			@Override
			public boolean hasVariable(String name) {
				return name.equals("cond1") || name.equals("cond2") || name.equals("elseVal");
			}
		};
	}

	private static void trivialTest(Type outputType, String expressionStr, Consumer<FunctionReturn> verifier) throws ParseException {
		ExpressionElement element = Parser.parse(expressionStr, IrisOptions.options);
		ExpressionResolver resolver = new ExpressionResolver(IrisFunctions.functions, x -> {
			if (x.equals("true") || x.equals("false")) {
				return Type.Boolean;
			} else {
				return null;
			}
		}, true);

		FunctionReturn functionReturn = new FunctionReturn();
		FunctionContext context = new FunctionContext() {
			@Override
			public Expression getVariable(String name) {
				if (name.equals("true")) {
					return new ConstantExpression(Type.Boolean) {
						@Override
						public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
							functionReturn.booleanReturn = true;
						}
					};
				} else if (name.equals("false")) {
					return new ConstantExpression(Type.Boolean) {
						@Override
						public void evaluateTo(FunctionContext context, FunctionReturn functionReturn) {
							functionReturn.booleanReturn = false;
						}
					};
				}

				return null;
			}

			@Override
			public boolean hasVariable(String name) {
				return name.equals("false") || name.equals("true");
			}
		};

		Expression expression = resolver.resolveExpression(outputType, element);
		expression.evaluateTo(context, functionReturn);

		verifier.accept(functionReturn);
	}
}

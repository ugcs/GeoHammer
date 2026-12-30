package com.ugcs.geohammer.api.service;

import com.ugcs.geohammer.api.ApiDoc;
import com.ugcs.geohammer.api.ApiParam;
import com.ugcs.geohammer.api.ApiReturn;
import com.ugcs.geohammer.util.Check;
import com.ugcs.geohammer.util.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;

@Service
public class ApiReferenceService {

    public String buildReference(List<Class<?>> types) {
        Check.notEmpty(types);

        Markdown md = new Markdown();

        for (Class<?> type : types) {
            appendType(md, type);
        }

        for (Class<?> type : getDependencies(types)) {
            appendType(md, type);
        }

        return md.toString();
    }

    private List<Class<?>> getDependencies(List<Class<?>> types) {
        Queue<Class<?>> queue = new ArrayDeque<>(types);
        Set<Class<?>> visited = new HashSet<>(types);
        List<Class<?>> dependencies = new ArrayList<>();

        while (!queue.isEmpty()) {
            Set<Class<?>> referencedTypes = getReferencedTypes(queue.remove());
            for (Class<?> referencedType : referencedTypes) {
                if (!referencedType.getPackageName().startsWith("com.ugcs.geohammer.api")) {
                    continue;
                }
                if (visited.add(referencedType)) {
                    queue.offer(referencedType);
                    dependencies.add(referencedType);
                }
            }
        }

        dependencies.sort(Comparator.comparing(Class::getSimpleName));
        return dependencies;
    }

    private Set<Class<?>> getReferencedTypes(Class<?> type) {
        Set<Class<?>> dependencies = new HashSet<>();
        RecordComponent[] recordComponents = type.getRecordComponents();
        if (recordComponents != null) {
            for (RecordComponent recordComponent : recordComponents) {
                dependencies.addAll(asClasses(recordComponent.getGenericType()));
            }
        }
        for (Method method : type.getDeclaredMethods()) {
            if (isExposed(method)) {
                dependencies.addAll(asClasses(method.getGenericReturnType()));
                for (Type parameterType : method.getGenericParameterTypes()) {
                    dependencies.addAll(asClasses(parameterType));
                }
            }
        }
        return dependencies;
    }

    private Set<Class<?>> asClasses(Type type) {
        if (type instanceof ParameterizedType parameterizedType) {
            Set<Class<?>> types = new HashSet<>(asClasses(parameterizedType.getRawType()));
            for (Type argument : parameterizedType.getActualTypeArguments()) {
                types.addAll(asClasses(argument));
            }
            return types;
        } else if (type instanceof GenericArrayType arrayType) {
            return asClasses(arrayType.getGenericComponentType());
        } else if (type instanceof Class<?> classType) {
            return Set.of(classType.isArray() ? classType.getComponentType() : classType);
        }
        return Set.of();
    }

    private void appendType(Markdown md, Class<?> type) {
        md.startSection(type.getSimpleName());
        if (type.isRecord()) {
            md.addBlock(Markdown.code(constructorSignature(type)));
        }
        md.addBlock(getApiDoc(type));
        if (type.isRecord()) {
            appendRecordComponents(md, type);
        }
        if (type.isEnum()) {
            appendEnumConstants(md, type);
        }
        appendMethods(md, type);
        md.endSection();
    }

    private void appendRecordComponents(Markdown md, Class<?> type) {
		RecordComponent[] recordComponents = type.getRecordComponents();
        if (recordComponents == null || recordComponents.length == 0) {
            return;
        }

        md.startSection("Attributes");
        md.startList();
        for (RecordComponent recordComponent : recordComponents) {
            String title = parameterAnnotation(recordComponent);
            md.addListItem(Markdown.code(title));
            String text = getApiDoc(recordComponent);
            md.addBlock(text);
        }
        md.endList();
        md.endSection();
    }

    private void appendEnumConstants(Markdown md, Class<?> type) {
        md.startSection("Enum Members");
        md.startList();
        for (Object constant : type.getEnumConstants()) {
            String constantName = ((Enum<?>) constant).name();
            md.addListItem(Markdown.code(constantName));
            String text = getApiDoc(getEnumField(type, constantName));
            md.addBlock(text);
        }
        md.endList();
        md.endSection();
    }

    private void appendMethods(Markdown md, Class<?> type) {
        List<Method> methods = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            if (isExposed(method)) {
                methods.add(method);
            }
        }
        if (methods.isEmpty()) {
            return;
        }

        methods.sort(Comparator.comparing(Method::getName)
                .thenComparingInt(Method::getParameterCount));

        md.startSection("Methods");
        for (Method method : methods) {
            appendMethod(md, method);
        }
        md.endSection();
    }

    // an argument and a result are listed below the text only when they have a description:
    // the signature already shows their names and types
    private void appendMethod(Markdown md, Method method) {
        md.startSection(Markdown.code(functionSignature(method)));
        md.addBlock(getApiDoc(method));

        appendMethodParameters(md, method);
        appendMethodReturn(md, method);
        md.endSection();
    }

    private void appendMethodParameters(Markdown md, Method method) {
        Map<String, ApiParam> apiParams = new HashMap<>();
        for (ApiParam apiParam : method.getAnnotationsByType(ApiParam.class)) {
            apiParams.put(apiParam.name(), apiParam);
        }
        if (apiParams.isEmpty()) {
            return;
        }

        md.addBlock(Markdown.italic("Parameters"));
        md.startList();
        for (Parameter parameter : method.getParameters()) {
            ApiParam apiParam = apiParams.get(parameter.getName());
            if (apiParam == null) {
                continue;
            }
            String title = parameterAnnotation(parameter);
            md.addListItem(Markdown.code(title));
            String text = apiParam.value();
            md.addBlock(text);
        }
        md.endList();
    }

    private void appendMethodReturn(Markdown md, Method method) {
        ApiReturn apiReturn = method.getAnnotation(ApiReturn.class);
        if (apiReturn == null) {
            return;
        }

        md.addBlock(Markdown.italic("Returns"));
        md.startList();
        String title = typeName(method.getAnnotatedReturnType());
        md.addListItem(Markdown.code(title));
        String text = apiReturn.value();
        md.addBlock(text);
        md.endList();
    }

    private String getApiDoc(AnnotatedElement element) {
        ApiDoc apiDoc = element != null
                ? element.getAnnotation(ApiDoc.class)
                : null;
        return apiDoc != null
                ? apiDoc.value()
                : Strings.empty();
    }

    private static boolean isExposed(Method method) {
        return Modifier.isPublic(method.getModifiers())
                && !method.isSynthetic()
                && !isRecordAccessor(method)
                && !isObjectMethod(method)
                && !isEnumMethod(method);
    }

    private static boolean isEnumMethod(Method method) {
        if (!method.getDeclaringClass().isEnum()) {
            return false;
        }
        return switch (method.getName()) {
            case "values" -> method.getParameterCount() == 0;
            case "valueOf" -> Arrays.equals(method.getParameterTypes(), new Class<?>[] {String.class});
            default -> false;
        };
    }

    private static boolean isObjectMethod(Method method) {
        try {
            Object.class.getMethod(method.getName(), method.getParameterTypes());
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static boolean isRecordAccessor(Method method) {
        Class<?> type = method.getDeclaringClass();
        if (!type.isRecord()) {
            return false;
        }
        RecordComponent[] recordComponents = type.getRecordComponents();
        if (recordComponents == null) {
            return false;
        }
        for (RecordComponent recordComponent : recordComponents) {
            if (Objects.equals(method, recordComponent.getAccessor())) {
                return true;
            }
        }
        return false;
    }

    private AnnotatedElement getEnumField(Class<?> type, String name) {
        try {
            return type.getField(name);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    // signatures

    private String constructorSignature(Class<?> recordType) {
        return recordType.getSimpleName()
                + "("
                + String.join(", ", parameterAnnotations(recordType.getRecordComponents()))
                + ")";
    }

    private String functionSignature(Method method) {
        return functionName(method)
                + "("
                + String.join(", ", parameterAnnotations(method.getParameters()))
                + ")"
                + returnAnnotation(method.getAnnotatedReturnType());
    }

    private String functionName(Method method) {
		String functionName = method.getName();
        return Modifier.isStatic(method.getModifiers())
                ? method.getDeclaringClass().getSimpleName() + '.' + functionName
                : functionName;
    }

    private String parameterAnnotation(Parameter parameter) {
        return parameter.getName() + ": " + typeName(parameter.getAnnotatedType());
    }

    private List<String> parameterAnnotations(Parameter[] parameters) {
        List<String> parameterAnnotations = new ArrayList<>(parameters.length);
        for (Parameter parameter : parameters) {
            parameterAnnotations.add(parameterAnnotation(parameter));
        }
        return parameterAnnotations;
    }

    private String parameterAnnotation(RecordComponent recordComponent) {
        return recordComponent.getName() + ": " + typeName(recordComponent.getAnnotatedType());
    }

    private List<String> parameterAnnotations(RecordComponent[] recordComponents) {
        List<String> parameterAnnotations = new ArrayList<>(recordComponents.length);
        for (RecordComponent recordComponent : recordComponents) {
            parameterAnnotations.add(parameterAnnotation(recordComponent));
        }
        return parameterAnnotations;
    }

    private String returnAnnotation(AnnotatedType returnType) {
        if (returnType.getType() == void.class) {
            return Strings.empty();
        }
        return " -> " + typeName(returnType);
    }

    private List<String> typeNames(Type[] types) {
        List<String> typeNames = new ArrayList<>(types.length);
        for (Type type : types) {
            typeNames.add(typeName(type));
        }
        return typeNames;
    }

    private String typeName(AnnotatedType type) {
        String typeName = typeName(type.getType());
        return type.isAnnotationPresent(Nullable.class)
                ? typeName + " | None"
                : typeName;
    }

    private String typeName(Type type) {
        Check.notNull(type);

		switch (type) {
		    case ParameterizedType parameterizedType -> {
                return genericTypeName(
                        parameterizedType.getRawType(),
                        parameterizedType.getActualTypeArguments()
                );
			}
            case TypeVariable<?> typeVariable -> {
                return typeVariable.getName();
            }
		    case GenericArrayType arrayType -> {
                return arrayTypeName(arrayType.getGenericComponentType());
			}
		    case Class<?> classType -> {
				if (classType.isArray()) {
					return arrayTypeName(classType.getComponentType());
				}
                return boxedTypeName(classType);
			}
		    default -> {
                return type.getTypeName();
			}
	    }
    }

    private String genericTypeName(Type type, Type[] typeArguments) {
        return typeName(type) + "<" + String.join(", ", typeNames(typeArguments)) + ">";
    }

    private String arrayTypeName(Type type) {
        return typeName(type) + "[]";
    }

    private String boxedTypeName(Class<?> type) {
        return switch (type.getName()) {
            case "java.lang.Boolean" -> "boolean";
            case "java.lang.Integer" -> "int";
            case "java.lang.Long" -> "long";
            case "java.lang.Float" -> "float";
            case "java.lang.Double" -> "double";
	        default -> type.getSimpleName();
        };
    }

    static class Markdown {

        private static final String INDENT = "  ";

        private final StringBuilder builder;

        private int sectionLevel;

        private int listLevel;

        public Markdown() {
            this.builder = new StringBuilder();
        }

        @Override
        public String toString() {
            return builder.toString();
        }

        private static String emphasize(String s, String decorator) {
            return decorator + s + decorator;
        }

        public static String bold(String s) {
            return emphasize(s, "**");
        }

        public static String italic(String s) {
            return emphasize(s, "*");
        }

        public static String code(String s) {
            return s.contains("`")
                    ? emphasize(s, "``")
                    : emphasize(s, "`");
        }


        private void add(String s) {
            builder.append(s);
        }

        private void add(String s, int repeat) {
            while (repeat-- > 0) {
                builder.append(s);
            }
        }

        public void addBlock(String s) {
			endBlock();
            List<String> lines = unwrapLines(s);
            for (String line : lines) {
                if (!line.isBlank() && listLevel > 0) {
                    add(INDENT, listLevel);
                }
                add(line);
                add("\n");
            }
            endBlock();
        }

        private static List<String> unwrapLines(String s) {
            s = Strings.nullToEmpty(s);

            List<String> lines = new ArrayList<>();
            StringBuilder lineBuilder = new StringBuilder();

            boolean codeBlock = false;
            for (String line : s.split("\n", -1)) {
                String content = line.strip();

                boolean heading = content.startsWith("#");
                boolean listItem = content.startsWith("- ");
                boolean codeFence = content.startsWith("```");

                if (codeFence) {
                    codeBlock = !codeBlock;
                }

                content = line.stripTrailing();
                if (heading || listItem || codeFence || codeBlock || content.isEmpty()) {
                    if (!lineBuilder.isEmpty()) {
                        lines.add(lineBuilder.toString());
                    }
                    if (content.isEmpty()) {
                        if (codeBlock || (!lines.isEmpty() && !lines.getLast().isEmpty())) {
                            lines.add(Strings.empty());
                        }
                        lineBuilder.setLength(0);
                    } else {
                        lineBuilder = new StringBuilder(content);
                    }
                } else {
                    if (!lineBuilder.isEmpty()) {
                        lineBuilder.append(' ').append(content.stripLeading());
                    } else {
                        lineBuilder.append(content);
                    }
                }
            }
            if (!lineBuilder.isEmpty()) {
                lines.add(lineBuilder.toString());
            }
            return lines;
        }

        private void endLine() {
            if (!builder.isEmpty() && builder.charAt(builder.length() - 1) != '\n') {
                builder.append('\n');
            }
        }

        public void endBlock() {
            if (!builder.isEmpty() && builder.charAt(builder.length() - 1) != '\n') {
                builder.append('\n');
            }
            if (builder.length() > 1 && builder.charAt(builder.length() - 2) != '\n') {
                builder.append('\n');
            }
        }

        public void startSection(String heading) {
            endBlock();
            add("#", ++sectionLevel);
            add(" ");
            add(heading);
            endBlock();
        }

        public void endSection() {
            sectionLevel = Math.max(0, sectionLevel - 1);
        }

        public void startList() {
            listLevel++;
        }

        public void addListItem(String s) {
            endLine();
            add(INDENT, Math.max(0, listLevel - 1));
            add("- ");
            add(s);
            endLine();
        }

        public void endList() {
            listLevel = Math.max(0, listLevel - 1);
        }
    }
}

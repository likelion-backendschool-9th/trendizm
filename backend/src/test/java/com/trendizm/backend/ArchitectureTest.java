package com.trendizm.backend;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaEnumConstant;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 루트 AGENTS.md "백엔드 구조 (헥사고날)"의 의존 규칙을 검사한다.
 * com.trendizm.backend 바로 아래 패키지(auth, feed, ...)를 각각 하나의 도메인으로 본다.
 * global의 하위 패키지(global.error, global.response, ...)는 모든 도메인이 import하는 공통 패키지라서 도메인으로 보지 않는다.
 * global 바로 아래 클래스는 도메인처럼 취급해서 다른 도메인이 import하면 위반이 된다.
 */
@DisplayName("헥사고날 아키텍처 규칙")
class ArchitectureTest {

    private static final String ROOT = "com.trendizm.backend";

    private static final String GLOBAL = ROOT + ".global";

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(ROOT);
    }

    @Test
    @DisplayName("컨트롤러는 서비스 인터페이스(in 포트)에만 의존하고 ServiceImpl, out 포트, out 어댑터를 참조하지 않는다")
    void 컨트롤러_의존_규칙() {
        noClasses().that().resideInAPackage(ROOT + "..adapter.in.web..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        ROOT + "..application.port.in..",
                        ROOT + "..application.port.out..",
                        ROOT + "..adapter.out..")
                .check(classes);
    }

    @Test
    @DisplayName("application 계층은 adapter 계층을 참조하지 않는다")
    void 서비스_의존_규칙() {
        noClasses().that().resideInAPackage(ROOT + "..application..")
                .should().dependOnClassesThat().resideInAPackage(ROOT + "..adapter..")
                .check(classes);
    }

    @Test
    @DisplayName("XxxServiceImpl은 다른 클래스가 직접 참조하지 않는다")
    void ServiceImpl_직접_참조_금지() {
        noClasses().that().resideOutsideOfPackage(ROOT + "..application.port.in..")
                .should().dependOnClassesThat().resideInAPackage(ROOT + "..application.port.in..")
                .check(classes);
    }

    @Test
    @DisplayName("JpaXxxRepository는 다른 클래스가 직접 참조하지 않는다")
    void JpaRepository_직접_참조_금지() {
        noClasses().that().resideOutsideOfPackage(ROOT + "..adapter.out.persistence..")
                .should().dependOnClassesThat().resideInAPackage(ROOT + "..adapter.out.persistence..")
                .check(classes);
    }

    @Test
    @DisplayName("in 포트(XxxService)는 엔티티 대신 DTO를 주고받는다")
    void in_포트는_엔티티를_노출하지_않는다() {
        noClasses().that().resideInAPackage(ROOT + "..application.port")
                .should().dependOnClassesThat().resideInAPackage(ROOT + "..domain..")
                .check(classes);
    }

    @Test
    @DisplayName("다른 도메인은 ServiceImpl에서 in 포트로만 호출하고, 다른 도메인의 DTO(dto, dto.command)와 이벤트(event) 외에는 참조하지 않는다")
    void 도메인_간_참조_규칙() {
        classes().that().resideInAPackage(ROOT + "..")
                .should(referenceOtherDomainsOnlyThroughInPort())
                .check(classes);
    }

    @Test
    @DisplayName("global은 도메인 패키지를 참조하지 않는다")
    void global_의존_규칙() {
        noClasses().that().resideInAPackage(GLOBAL + "..")
                .should().dependOnClassesThat(
                        resideInAPackage(ROOT + "..").and(resideOutsideOfPackage(GLOBAL + "..")))
                .allowEmptyShould(true) // global이 아직 없는 브랜치에서도 통과하도록
                .check(classes);
    }

    @Test
    @DisplayName("도메인끼리 순환 참조하지 않는다")
    void 도메인_순환_참조_금지() {
        slices().matching(ROOT + ".(*)..")
                .should().beFreeOfCycles()
                .check(classes);
    }

    @Test
    @DisplayName("서비스 클래스에는 @Transactional(readOnly = true)를 붙인다")
    void 서비스_트랜잭션_규칙() {
        classes().that().resideInAPackage(ROOT + "..application.port.in..")
                .and().areAnnotatedWith(Service.class)
                .should().beAnnotatedWith(readOnlyTransactional())
                .check(classes);
    }

    @Test
    @DisplayName("JpaXxxRepository는 JpaRepository와 같은 도메인의 out 포트를 함께 상속하는 인터페이스다")
    void JpaRepository_구조_규칙() {
        classes().that().resideInAPackage(ROOT + "..adapter.out.persistence..")
                .should().beInterfaces()
                .andShould().beAssignableTo(JpaRepository.class)
                .andShould(extendOutPortOfSameDomain())
                .check(classes);
    }

    @Test
    @DisplayName("요청 DTO와 응답 DTO는 record다")
    void DTO는_record다() {
        classes().that().resideInAnyPackage(ROOT + "..application.dto..", ROOT + "..adapter.in.web.dto..")
                .should().beAssignableTo(Record.class)
                .check(classes);
    }

    @Test
    @DisplayName("application/dto 바로 아래 파일은 XxxResponse만 둔다 (그 안에 넣은 record와 dto.command는 제외)")
    void dto_이름_규칙() {
        classes().that().resideInAPackage(ROOT + ".*.application.dto")
                .and().areTopLevelClasses()
                .should().haveSimpleNameEndingWith("Response")
                .check(classes);
    }

    @Test
    @DisplayName("application/dto의 하위 패키지는 command(서비스 입력값) 하나뿐이다")
    void dto_하위_패키지_규칙() {
        classes().that().resideInAPackage(ROOT + ".*.application.dto..")
                .should().resideInAnyPackage(ROOT + ".*.application.dto", ROOT + ".*.application.dto.command")
                .check(classes);
    }

    @Test
    @DisplayName("같은 도메인 엔티티를 참조하는 XxxResponse(그 안에 넣은 record 포함)는 정적 팩토리 from(entity)로 만든다 (엔티티를 참조하지 않는 묶음 응답은 제외)")
    void Response는_from으로_만든다() {
        classes().that().resideInAPackage(ROOT + "..application.dto..")
                .and(areResponsesOrNestedInResponse())
                .should(haveFromEntityFactory())
                .check(classes);
    }

    @Test
    @DisplayName("같은 도메인의 응답 record 하나를 받는 of(X)는 X를 옮기는 사본이라 X와 필드 이름·타입·순서가 같다 (다른 도메인 값을 바꿔 담는 of는 제외)")
    void 사본_응답은_원본과_필드가_같다() {
        classes().that().resideInAPackage(ROOT + ".*.application.dto")
                .and().areAssignableTo(Record.class)
                .should(haveSameComponentsAsCopySource())
                .check(classes);
    }

    @Test
    @DisplayName("엔티티는 protected 기본 생성자와 정적 팩토리 create(...)를 가진다")
    void 엔티티_생성_규칙() {
        classes().that().areAnnotatedWith(Entity.class)
                .should(haveProtectedNoArgConstructor())
                .andShould(haveCreateFactory())
                .check(classes);
    }

    @Test
    @DisplayName("엔티티는 <도메인>.domain.entity 패키지에 둔다")
    void 엔티티_위치_규칙() {
        classes().that().areAnnotatedWith(Entity.class)
                .should().resideInAPackage(ROOT + ".*.domain.entity")
                .check(classes);
    }

    @Test
    @DisplayName("엔티티의 enum 필드는 @Enumerated(EnumType.STRING)으로 저장한다 (빠뜨리면 기본값 ORDINAL)")
    void enum_칼럼은_STRING으로_저장한다() {
        classes().that().areAnnotatedWith(Entity.class)
                .or().areAnnotatedWith(MappedSuperclass.class)
                .or().areAnnotatedWith(Embeddable.class)
                .should(storeEnumFieldsAsString())
                .check(classes);
    }

    private static ArchCondition<JavaClass> extendOutPortOfSameDomain() {
        return new ArchCondition<>("같은 도메인의 application.port.out 인터페이스를 상속한다") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String outPortPackage = ROOT + "." + domainOf(javaClass) + ".application.port.out";
                boolean extendsOutPort = javaClass.getRawInterfaces().stream()
                        .anyMatch(parent -> parent.getPackageName().equals(outPortPackage));
                events.add(new SimpleConditionEvent(javaClass, extendsOutPort,
                        javaClass.getName() + "가 " + outPortPackage + "의 인터페이스를 상속하지 않는다"));
            }
        };
    }

    private static ArchCondition<JavaClass> storeEnumFieldsAsString() {
        return new ArchCondition<>("enum 필드에 @Enumerated(EnumType.STRING)을 붙인다") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                for (JavaField field : javaClass.getFields()) {
                    if (!field.getRawType().isEnum()
                            || field.getModifiers().contains(JavaModifier.STATIC)
                            || field.isAnnotatedWith(Transient.class)) {
                        continue;
                    }
                    // @Enumerated를 빠뜨려도 JPA 기본값은 ORDINAL이라 같은 문제가 생긴다
                    boolean storedAsString = field.tryGetAnnotationOfType(Enumerated.class.getName())
                            .flatMap(annotation -> annotation.get("value"))
                            .filter(JavaEnumConstant.class::isInstance)
                            .map(value -> ((JavaEnumConstant) value).name().equals(EnumType.STRING.name()))
                            .orElse(false);
                    events.add(new SimpleConditionEvent(field, storedAsString,
                            field.getFullName() + "에 @Enumerated(EnumType.STRING)이 없다"));
                }
            }
        };
    }

    /** 패키지가 basePackage이거나 그 하위 패키지면 true (예: member.domain, member.domain.entity) */
    private static boolean isInPackage(JavaClass javaClass, String basePackage) {
        String packageName = javaClass.getPackageName();
        return packageName.equals(basePackage) || packageName.startsWith(basePackage + ".");
    }

    private static ArchCondition<JavaClass> haveFromEntityFactory() {
        return new ArchCondition<>("같은 도메인 엔티티를 참조하면 public static from(같은 도메인 엔티티)를 가진다") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String domainPackage = ROOT + "." + domainOf(javaClass) + ".domain";
                // 엔티티를 참조하지 않는 응답은 from(entity)로 만들 수 없으니 검사하지 않는다.
                // 예: 다른 응답과 값을 묶은 응답(순위 스냅샷, 탭 목록, 처리 결과 개수), 엔티티가 없는 도메인(auth)의 응답.
                // 엔티티는 domain/entity에 있으므로 domain과 그 하위 패키지를 모두 본다.
                // domain/enums의 enum 같은 클래스는 엔티티로 세지 않도록 @Entity로 판단한다.
                boolean referencesEntity = javaClass.getDirectDependenciesFromSelf().stream()
                        .map(dependency -> dependency.getTargetClass().getBaseComponentType())
                        .anyMatch(target -> isInPackage(target, domainPackage) && target.isAnnotatedWith(Entity.class));
                if (!referencesEntity) {
                    return;
                }
                boolean hasFrom = javaClass.getMethods().stream()
                        .filter(method -> method.getName().equals("from"))
                        .filter(method -> method.getModifiers().containsAll(Set.of(JavaModifier.PUBLIC, JavaModifier.STATIC)))
                        .filter(method -> method.getRawReturnType().equals(javaClass))
                        .anyMatch(method -> method.getRawParameterTypes().size() == 1
                                && isInPackage(method.getRawParameterTypes().get(0), domainPackage)
                                && method.getRawParameterTypes().get(0).isAnnotatedWith(Entity.class));
                events.add(new SimpleConditionEvent(javaClass, hasFrom,
                        javaClass.getName() + "에 public static from(" + domainPackage + "의 엔티티)가 없다"));
            }
        };
    }

    /** 이름이 Response로 끝나는 클래스와, 맨 바깥 클래스가 그런 클래스인 중첩 클래스(예: ItemsResponse.Create) */
    private static DescribedPredicate<JavaClass> areResponsesOrNestedInResponse() {
        return new DescribedPredicate<>("XxxResponse이거나 XxxResponse 안에 넣은 클래스") {
            @Override
            public boolean test(JavaClass javaClass) {
                JavaClass outermost = javaClass;
                while (outermost.getEnclosingClass().isPresent()) {
                    outermost = outermost.getEnclosingClass().get();
                }
                return outermost.getSimpleName().endsWith("Response");
            }
        };
    }

    /**
     * 같은 도메인의 application/dto에 있는 다른 record 하나만 받는 static of(X)는, 여러 URL이 같은 값을 돌려줄 때
     * 공통으로 만든 X를 URL 응답으로 옮기는 사본으로 본다. X에 필드를 추가하고 사본에 빠뜨리면 컴파일과 다른 테스트는
     * 통과하므로 여기서 막는다. 사본이 자기 자신을 담는 자리(예: 대댓글 목록)는 X의 같은 자리에 X가 있으면 같다고 본다.
     * 다른 도메인의 값을 받아 일부만 담거나 바꿔 담는 of(예: AdminMemeResponse.AiFlag)는 사본이 아니라서 검사하지 않는다.
     */
    private static ArchCondition<JavaClass> haveSameComponentsAsCopySource() {
        return new ArchCondition<>("같은 도메인의 응답 record 하나를 받는 of(X)가 있으면 X와 필드 이름·타입·순서가 같다") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String dtoPackage = ROOT + "." + domainOf(javaClass) + ".application.dto";
                for (JavaMethod method : javaClass.getMethods()) {
                    if (!method.getName().equals("of")
                            || !method.getModifiers().contains(JavaModifier.STATIC)
                            || !method.getRawReturnType().equals(javaClass)
                            || method.getRawParameterTypes().size() != 1) {
                        continue;
                    }
                    JavaClass source = method.getRawParameterTypes().get(0);
                    if (source.equals(javaClass)
                            || !source.isAssignableTo(Record.class)
                            || !source.getPackageName().equals(dtoPackage)) {
                        continue;
                    }
                    Class<?> copy = javaClass.reflect();
                    Class<?> original = source.reflect();
                    events.add(new SimpleConditionEvent(method, sameComponents(copy, original),
                            method.getFullName() + "는 " + source.getSimpleName() + "를 옮기는 사본인데 필드가 다르다. "
                                    + describeDifference(copy, original)));
                }
            }
        };
    }

    private static boolean sameComponents(Class<?> copy, Class<?> original) {
        RecordComponent[] copyComponents = copy.getRecordComponents();
        RecordComponent[] originalComponents = original.getRecordComponents();
        if (copyComponents.length != originalComponents.length) {
            return false;
        }
        for (int i = 0; i < copyComponents.length; i++) {
            RecordComponent copyComponent = copyComponents[i];
            RecordComponent originalComponent = originalComponents[i];
            if (!copyComponent.getName().equals(originalComponent.getName())
                    || !sameType(copyComponent.getGenericType(), originalComponent.getGenericType(), copy, original)) {
                return false;
            }
        }
        return true;
    }

    /** 사본 자리에 사본 자신이 있으면 원본 자리에 원본이 있을 때 같다고 본다. 제네릭 타입은 타입 인자까지 비교한다 */
    private static boolean sameType(Type copyType, Type originalType, Class<?> copy, Class<?> original) {
        if (copyType.equals(copy)) {
            return originalType.equals(original);
        }
        if (copyType instanceof ParameterizedType copyParameterized
                && originalType instanceof ParameterizedType originalParameterized) {
            Type[] copyArguments = copyParameterized.getActualTypeArguments();
            Type[] originalArguments = originalParameterized.getActualTypeArguments();
            if (!copyParameterized.getRawType().equals(originalParameterized.getRawType())
                    || copyArguments.length != originalArguments.length) {
                return false;
            }
            for (int i = 0; i < copyArguments.length; i++) {
                if (!sameType(copyArguments[i], originalArguments[i], copy, original)) {
                    return false;
                }
            }
            return true;
        }
        return copyType.equals(originalType);
    }

    /** 한쪽에만 있는 필드를 보여 준다. 필드는 같고 순서만 다르면 두 순서를 보여 준다 */
    private static String describeDifference(Class<?> copy, Class<?> original) {
        List<String> copyFields = describeComponents(copy);
        List<String> originalFields = describeComponents(original);
        List<String> onlyCopy = copyFields.stream().filter(field -> !originalFields.contains(field)).toList();
        List<String> onlyOriginal = originalFields.stream().filter(field -> !copyFields.contains(field)).toList();
        if (onlyCopy.isEmpty() && onlyOriginal.isEmpty()) {
            return "순서가 다르다. 사본 " + copyFields + ", 원본 " + originalFields;
        }
        return "사본에만 " + onlyCopy + ", 원본에만 " + onlyOriginal;
    }

    /** "타입 이름" 목록. 타입은 패키지를 빼고 쓴다 (예: List<ItemPreviewResponse> topRecommendations) */
    private static List<String> describeComponents(Class<?> record) {
        return Arrays.stream(record.getRecordComponents())
                .map(component -> component.getGenericType().getTypeName().replaceAll("\\b[a-z][a-z0-9_]*\\.", "")
                        + " " + component.getName())
                .toList();
    }

    private static ArchCondition<JavaClass> haveProtectedNoArgConstructor() {
        return new ArchCondition<>("protected 기본 생성자를 가진다") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                boolean hasProtectedNoArg = javaClass.getConstructors().stream()
                        .anyMatch(constructor -> constructor.getRawParameterTypes().isEmpty()
                                && constructor.getModifiers().contains(JavaModifier.PROTECTED));
                events.add(new SimpleConditionEvent(javaClass, hasProtectedNoArg,
                        javaClass.getName() + "에 protected 기본 생성자가 없다"));
            }
        };
    }

    private static ArchCondition<JavaClass> haveCreateFactory() {
        return new ArchCondition<>("public static create(...)를 가진다") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                boolean hasCreate = javaClass.getMethods().stream()
                        .filter(method -> method.getName().equals("create"))
                        .filter(method -> method.getModifiers().containsAll(Set.of(JavaModifier.PUBLIC, JavaModifier.STATIC)))
                        .anyMatch(method -> method.getRawReturnType().equals(javaClass));
                events.add(new SimpleConditionEvent(javaClass, hasCreate,
                        javaClass.getName() + "에 public static create(...)가 없다"));
            }
        };
    }

    /**
     * 다른 도메인 B를 참조할 때 허용하는 경우:
     * - B.application.dto, B.application.dto.command, B.application.event (어느 클래스에서든)
     * - B.application.port의 XxxService 인터페이스 (A.application.port.in의 ServiceImpl에서만)
     */
    private static ArchCondition<JavaClass> referenceOtherDomainsOnlyThroughInPort() {
        return new ArchCondition<>("다른 도메인은 in 포트와 application.dto·dto.command·event로만 참조한다") {
            @Override
            public void check(JavaClass origin, ConditionEvents events) {
                String originDomain = domainOf(origin);
                if (originDomain == null) {
                    return;
                }
                for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                    JavaClass target = dependency.getTargetClass().getBaseComponentType();
                    String targetDomain = domainOf(target);
                    if (targetDomain == null || targetDomain.equals(originDomain)) {
                        continue;
                    }
                    if (!isAllowed(origin, originDomain, target, targetDomain)) {
                        events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                    }
                }
            }
        };
    }

    private static boolean isAllowed(JavaClass origin, String originDomain, JavaClass target, String targetDomain) {
        String targetPackage = target.getPackageName();
        String targetApplication = ROOT + "." + targetDomain + ".application";
        if (targetPackage.equals(targetApplication + ".dto")
                || targetPackage.equals(targetApplication + ".dto.command")
                || targetPackage.equals(targetApplication + ".event")) {
            return true;
        }
        boolean targetIsInPort = targetPackage.equals(ROOT + "." + targetDomain + ".application.port");
        boolean originIsServiceImpl = origin.getPackageName().equals(ROOT + "." + originDomain + ".application.port.in");
        return targetIsInPort && originIsServiceImpl;
    }

    /** com.trendizm.backend.<도메인>... 이면 도메인 이름, 루트 패키지·global 하위 패키지·외부 클래스면 null */
    private static String domainOf(JavaClass javaClass) {
        String packageName = javaClass.getPackageName();
        if (!packageName.startsWith(ROOT + ".") || packageName.startsWith(GLOBAL + ".")) {
            return null;
        }
        String rest = packageName.substring(ROOT.length() + 1);
        int dot = rest.indexOf('.');
        return dot < 0 ? rest : rest.substring(0, dot);
    }

    private static DescribedPredicate<JavaAnnotation<?>> readOnlyTransactional() {
        return new DescribedPredicate<>("@Transactional(readOnly = true)") {
            @Override
            public boolean test(JavaAnnotation<?> annotation) {
                return annotation.getRawType().isEquivalentTo(Transactional.class)
                        && Boolean.TRUE.equals(annotation.get("readOnly").orElse(false));
            }
        };
    }
}

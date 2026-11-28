<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Campus Exchange</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
    <jsp:include page="/WEB-INF/views/common/header.jsp"/>
    <main class="hero">
        <section class="hero-copy">
            <p class="eyebrow">Campus resource exchange</p>
            <h1>Give useful things a second life.</h1>
            <p>ReUseLoop helps students and departments share books, equipment and materials instead of letting them go unused.</p>
            <div class="hero-actions">
                <a class="btn" href="${pageContext.request.contextPath}/resources">Browse resources</a>
                <a class="btn secondary" href="${pageContext.request.contextPath}/resources/publish">Publish a resource</a>
            </div>
        </section>
        <aside class="hero-panel">
            <h2>Welcome back<c:if test="${not empty sessionScope.authUser}">, <c:out value="${sessionScope.authUser.fullName}"/></c:if>.</h2>
            <p>Browse what is available, reserve what you need, and keep every exchange fair with a FIFO waiting list.</p>
        </aside>
    </main>
    <jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>

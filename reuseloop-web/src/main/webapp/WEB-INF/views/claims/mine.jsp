<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - My Claims</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>

<main>
    <h1>My Claims and Waiting List</h1>

    <c:if test="${param.cancelled == '1'}">
        <p class="toast success">Claim cancelled.</p>
    </c:if>
    <c:if test="${not empty param.error}">
        <p class="toast error"><c:out value="${param.error}"/></p>
    </c:if>

    <c:if test="${empty claims}">
        <div class="empty">
            <p>You have not requested any resources yet.</p>
            <p><a href="${contextPath}/resources">Browse resources</a></p>
        </div>
    </c:if>

    <c:if test="${not empty claims}">
        <div class="list">
            <c:forEach items="${claims}" var="claim">
                <div class="card" style="margin-bottom:0.75rem;">
                    <h2>
                        <a href="${contextPath}/resources/detail?id=${claim.itemId}">
                            <c:out value="${claim.itemTitle}"/>
                        </a>
                    </h2>
                    <div class="meta">
                        <span class="badge <c:out value="${claim.statusValue}"/>"><c:out value="${claim.statusValue}"/></span>
                        <span><strong>Requested:</strong> <c:out value="${claim.createdAt}"/></span>
                        <c:if test="${not empty claim.decidedAt}">
                            <span><strong>Decided:</strong> <c:out value="${claim.decidedAt}"/></span>
                        </c:if>
                    </div>
                    <c:if test="${not empty claim.message}">
                        <p><c:out value="${claim.message}"/></p>
                    </c:if>
                    <c:if test="${claim.pending}">
                        <form method="post" action="${contextPath}/claims/cancel" style="display:inline;">
                            <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                            <input type="hidden" name="id" value="${claim.id}"/>
                            <button type="submit" class="btn-outline delete" onclick="return confirm('Leave the waiting list?')">Cancel claim</button>
                        </form>
                    </c:if>
                </div>
            </c:forEach>
        </div>
    </c:if>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>

<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Waiting List</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>

<main>
    <h1>Waiting List</h1>

    <c:if test="${param.rejected == '1'}">
        <p class="toast success">Claim rejected.</p>
    </c:if>

    <p>
        <strong>Resource:</strong>
        <a href="${contextPath}/resources/detail?id=${queue.item.id}">
            <c:out value="${queue.item.title}"/>
        </a>
        <span class="badge <c:out value="${queue.item.status}"/>"><c:out value="${queue.item.status}"/></span>
    </p>

    <c:if test="${empty queue.pendingClaims}">
        <div class="empty"><p>The waiting list is empty.</p></div>
    </c:if>

    <c:if test="${not empty queue.pendingClaims}">
        <h2>Pending claims (FIFO)</h2>
        <c:forEach items="${queue.pendingClaims}" var="claim" varStatus="loop">
            <div class="card" style="margin-bottom:0.75rem;">
                <div class="meta">
                    <span><strong>Position:</strong> <c:out value="${loop.index + 1}"/></span>
                    <span><strong>Claimant:</strong> <c:out value="${claim.claimantName}"/></span>
                    <span><strong>Requested:</strong> <c:out value="${claim.createdAt}"/></span>
                </div>
                <c:if test="${not empty claim.message}">
                    <p><c:out value="${claim.message}"/></p>
                </c:if>
                <form method="post" action="${contextPath}/claims/reject" style="display:inline;">
                    <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                    <input type="hidden" name="id" value="${claim.id}"/>
                    <button type="submit" class="btn-outline delete" onclick="return confirm('Reject this claim?')">Reject claim</button>
                </form>
            </div>
        </c:forEach>
    </c:if>

    <c:if test="${not empty queue.decidedClaims}">
        <h2>Decided claims</h2>
        <c:forEach items="${queue.decidedClaims}" var="claim">
            <div class="card" style="margin-bottom:0.75rem;">
                <div class="meta">
                    <span class="badge <c:out value="${claim.statusValue}"/>"><c:out value="${claim.statusValue}"/></span>
                    <span><strong>Claimant:</strong> <c:out value="${claim.claimantName}"/></span>
                    <span><strong>Requested:</strong> <c:out value="${claim.createdAt}"/></span>
                </div>
            </div>
        </c:forEach>
    </c:if>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>

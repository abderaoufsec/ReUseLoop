<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="contextPath" value="${pageContext.request.contextPath}"/>
<c:set var="csrfToken" value="${sessionScope.csrfToken}"/>
<header>
    <nav class="navbar">
        <a class="brand" href="${contextPath}/home">ReUseLoop</a>
        <div class="nav-links">
            <a href="${contextPath}/resources">Browse Resources</a>
            <c:if test="${not empty sessionScope.authUser}">
                <a href="${contextPath}/resources/mine">My Resources</a>
                <a href="${contextPath}/reservations/mine">My Reservations</a>
                <a href="${contextPath}/claims/mine">My Claims</a>
                <a href="${contextPath}/exchanges/mine">My Exchanges</a>
                <a href="${contextPath}/notifications">Notifications<c:if test="${unreadNotificationCount gt 0}"> (<c:out value="${unreadNotificationCount}"/>)</c:if></a>
                <c:if test="${sessionScope.authUser.staffOrAdmin}">
                    <a href="${contextPath}/staff/resources">Department Resources</a>
                </c:if>
                <c:if test="${sessionScope.authUser.admin}">
                    <a href="${contextPath}/admin/dashboard">Admin Area</a>
                </c:if>
                <form method="post" action="${contextPath}/logout" style="display:inline;">
                    <input type="hidden" name="csrfToken" value="${csrfToken}">
                    <button type="submit" class="btn-outline">Sign out</button>
                </form>
            </c:if>
        </div>
    </nav>
</header>

<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Department Resources</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>
<c:set var="authUser" value="${sessionScope.authUser}"/>
<c:set var="isAdmin" value="${sessionScope.authUser.admin}"/>

<main>
    <h1>Department Resources</h1>
    <p>Resources owned by members of your department. Staff and administrators may manage these resources.</p>
    <c:if test="${not empty department}">
        <p class="meta">Department: <strong><c:out value="${department}"/></strong></p>
    </c:if>

    <c:if test="${not empty error}">
        <p class="toast error"><c:out value="${error}"/></p>
    </c:if>

    <div class="toolbar">
        <a href="${contextPath}/resources/publish" class="btn">+ Publish a resource</a>
    </div>

    <c:set var="totalPages" value="${(total + limit - 1) div limit}"/>
    <c:if test="${total == 0}">
        <div class="empty">
            <p>No resources published in your department yet.</p>
        </div>
    </c:if>
    <c:if test="${total > 0}">
        <p class="meta">Showing <c:out value="${offset + 1}"/> to <c:out value="${offset + fn:length(resources)}"/> of <c:out value="${total}"/> resources.</p>
        <div class="grid">
            <c:forEach items="${resources}" var="resource">
                <c:set var="canManage" value="${isAdmin or authUser.id == resource.ownerId or (authUser.staffOrAdmin and authUser.department == resource.ownerDepartment)}"/>
                <div class="card">
                    <c:if test="${not empty resource.imageUrl}">
                        <img src="${contextPath}/images/<c:out value='${resource.imageUrl}'/>" alt="<c:out value="${resource.title}"/>">
                    </c:if>
                    <h2><a href="${contextPath}/resources/detail?id=${resource.id}"><c:out value="${resource.title}"/></a></h2>
                    <div class="meta">
                        <span><strong>Category:</strong> <c:out value="${resource.categoryName}"/></span>
                        <span><strong>Condition:</strong> <c:out value="${resource.itemCondition}"/></span>
                        <span class="badge <c:out value="${resource.status}"/>"><c:out value="${resource.status}"/></span>
                        <span><strong>Quantity:</strong> <c:out value="${resource.quantity}"/></span>
                        <span><strong>Location:</strong> <c:out value="${resource.location}"/></span>
                        <span><strong>Owner:</strong> <c:out value="${resource.ownerDepartment}"/></span>
                    </div>
                    <c:if test="${canManage}">
                        <div class="actions">
                            <a href="${contextPath}/resources/edit?id=${resource.id}">Edit</a>
                            <form class="delete-form" method="post" action="${contextPath}/resources/delete">
                                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                                <input type="hidden" name="id" value="${resource.id}"/>
                                <button type="submit" class="delete" onclick="return confirm('Delete this resource?')">Delete</button>
                            </form>
                        </div>
                    </c:if>
                </div>
            </c:forEach>
        </div>
        <div class="pagination">
            <c:url var="previousUrl" value="/staff/resources">
                <c:param name="department" value="${department}"/>
                <c:param name="page" value="${page - 1}"/>
            </c:url>
            <c:url var="nextUrl" value="/staff/resources">
                <c:param name="department" value="${department}"/>
                <c:param name="page" value="${page + 1}"/>
            </c:url>
            <c:if test="${page > 1}">
                <a href="${previousUrl}">Previous</a>
            </c:if>
            <c:if test="${page <= 1}">
                <span class="disabled">Previous</span>
            </c:if>
            <span>Page <b>${page}</b> of <b><fmt:formatNumber value="${totalPages}" maxFractionDigits="0"/></b></span>
            <c:if test="${hasNext}">
                <a href="${nextUrl}">Next</a>
            </c:if>
            <c:if test="${not hasNext}">
                <span class="disabled">Next</span>
            </c:if>
        </div>
    </c:if>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>

import { initializeApp } from "https://www.gstatic.com/firebasejs/10.8.1/firebase-app.js";
import { getFirestore, collection, onSnapshot, doc, setDoc, deleteDoc, updateDoc, getDoc } from "https://www.gstatic.com/firebasejs/10.8.1/firebase-firestore.js";
import { getAuth, signInWithEmailAndPassword, createUserWithEmailAndPassword, updateProfile, onAuthStateChanged, signOut } from "https://www.gstatic.com/firebasejs/10.8.1/firebase-auth.js";

const firebaseConfig = {
  apiKey: "AIzaSyADNm_mAqXjii-pULmaSZv6lIU578gWPqQ",
  authDomain: "taskmanager-e49cc.firebaseapp.com",
  projectId: "taskmanager-e49cc",
  storageBucket: "taskmanager-e49cc.firebasestorage.app",
  messagingSenderId: "186923503984",
  appId: "1:186923503984:web:b5c21a9a5a544e8941ffb5",
  measurementId: "G-3Q7G17CY3R"
};

const app = initializeApp(firebaseConfig);
const db = getFirestore(app);
const auth = getAuth(app);

// DOM Elements
const authScreen = document.getElementById('authScreen');
const dashboardScreen = document.getElementById('dashboardScreen');
const loginForm = document.getElementById('loginForm');
const emailInput = document.getElementById('emailInput');
const passwordInput = document.getElementById('passwordInput');
const loginBtn = document.getElementById('loginBtn');
const loginError = document.getElementById('loginError');
const showRegisterBtn = document.getElementById('showRegisterBtn');
const registerForm = document.getElementById('registerForm');
const regNameInput = document.getElementById('regNameInput');
const regEmailInput = document.getElementById('regEmailInput');
const regPasswordInput = document.getElementById('regPasswordInput');
const registerBtn = document.getElementById('registerBtn');
const showLoginBtn = document.getElementById('showLoginBtn');
const registerError = document.getElementById('registerError');
const logoutBtn = document.getElementById('logoutBtn');
const tasksGrid = document.getElementById('tasksGrid');
const loader = document.getElementById('loader');
const totalTasksEl = document.getElementById('totalTasks');
const urgentTasksEl = document.getElementById('urgentTasks');
const categoryTabs = document.getElementById('categoryTabs');

// Modal Elements
const fabAddTask = document.getElementById('fabAddTask');
const taskModal = document.getElementById('taskModal');
const closeModalBtn = document.getElementById('closeModalBtn');
const taskForm = document.getElementById('taskForm');
const modalTitle = document.getElementById('modalTitle');
const taskIdInput = document.getElementById('taskIdInput');
const taskTitleInput = document.getElementById('taskTitleInput');
const taskDescInput = document.getElementById('taskDescInput');
const taskCategoryInput = document.getElementById('taskCategoryInput');
const taskAssignedInput = document.getElementById('taskAssignedInput');
const taskDeadlineInput = document.getElementById('taskDeadlineInput');
const taskPrivateInput = document.getElementById('taskPrivateInput');

const tasksRef = collection(db, 'tasks');
let unsubscribeTasks = null;
let currentUserName = "משתמש";
let isManager = false;
let userEmail = "";
let allFetchedTasks = [];
let currentSelectedCategory = "הכל";

// Auth Logic
onAuthStateChanged(auth, async (user) => {
    if (user) {
        currentUserName = user.displayName || "משתמש";
        userEmail = user.email || "";
        
        // Fetch Admin roles from settings/admins
        try {
            const adminDoc = await getDoc(doc(db, "settings", "admins"));
            if (adminDoc.exists()) {
                const emails = adminDoc.data().emails || [];
                if (emails.includes(userEmail.toLowerCase()) || userEmail.toLowerCase() === "yatziky@gmail.com") {
                    isManager = true;
                }
            }
        } catch(e) { console.error(e); }

        authScreen.style.display = 'none';
        dashboardScreen.style.display = 'block';
        
        // Populate current user if not manager so they assign themselves
        if (!isManager) {
            taskAssignedInput.value = currentUserName;
            taskAssignedInput.disabled = true; // Employee only assigns to self
        } else {
            taskAssignedInput.disabled = false;
        }

        fetchTasks();
    } else {
        isManager = false;
        authScreen.style.display = 'flex';
        dashboardScreen.style.display = 'none';
        if (unsubscribeTasks) unsubscribeTasks();
    }
});

loginForm.addEventListener('submit', (e) => {
    e.preventDefault();
    loginBtn.textContent = 'מתחבר...'; loginBtn.disabled = true; loginError.textContent = '';
    signInWithEmailAndPassword(auth, emailInput.value, passwordInput.value)
        .then(() => { loginBtn.textContent = 'התחבר 🚀'; loginBtn.disabled = false; })
        .catch((err) => {
            loginBtn.textContent = 'התחבר 🚀'; loginBtn.disabled = false;
            loginError.textContent = 'שגיאה: אימייל או סיסמה שגויים.';
        });
});

showRegisterBtn.addEventListener('click', () => {
    loginForm.style.display = 'none';
    registerForm.style.display = 'block';
});

showLoginBtn.addEventListener('click', () => {
    registerForm.style.display = 'none';
    loginForm.style.display = 'block';
});

registerForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    registerBtn.textContent = 'נרשם...'; registerBtn.disabled = true; registerError.textContent = '';
    try {
        const userCred = await createUserWithEmailAndPassword(auth, regEmailInput.value, regPasswordInput.value);
        await updateProfile(userCred.user, { displayName: regNameInput.value });
        await setDoc(doc(db, 'users', userCred.user.uid), {
            uid: userCred.user.uid,
            email: regEmailInput.value,
            name: regNameInput.value,
            isApproved: true,
            createdAt: Date.now()
        });
        registerBtn.textContent = 'הרשם 📝'; registerBtn.disabled = false;
    } catch (err) {
        registerBtn.textContent = 'הרשם 📝'; registerBtn.disabled = false;
        registerError.textContent = 'שגיאה: ' + err.message;
    }
});

logoutBtn.addEventListener('click', () => signOut(auth));

// Fetch Tasks
function fetchTasks() {
    loader.style.display = 'flex';
    tasksGrid.innerHTML = '';
    
    unsubscribeTasks = onSnapshot(tasksRef, (snapshot) => {
        loader.style.display = 'none';
        tasksGrid.innerHTML = '';
        
        let total = 0; let urgentCount = 0;

        // Sorting (Urgent first, then deadline)
        let tasksList = [];
        snapshot.forEach((doc) => { tasksList.push({ id: doc.id, ...doc.data() }); });
        
        tasksList.sort((a, b) => {
            if (a.isUrgent !== b.isUrgent) return a.isUrgent ? -1 : 1;
            if (a.deadline && b.deadline) return a.deadline - b.deadline;
            return 0;
        });

        allFetchedTasks = [];
        tasksList.forEach(task => {
            const assignedToArr = Array.isArray(task.assignedTo) ? task.assignedTo : [];
            if (task.isPrivate) {
                if (task.createdBy === currentUserName) allFetchedTasks.push(task);
            } else {
                if (isManager || assignedToArr.includes(currentUserName) || assignedToArr.includes('כולם') || task.createdBy === currentUserName) {
                    allFetchedTasks.push(task);
                }
            }
        });

        renderDashboard();
    });
}

function renderDashboard() {
    const categories = ["הכל"];
    allFetchedTasks.forEach(t => {
        const cat = t.category || "כללי";
        if (!categories.includes(cat)) categories.push(cat);
    });
    
    if (!categories.includes(currentSelectedCategory)) {
        currentSelectedCategory = "הכל";
    }
    
    categoryTabs.innerHTML = '';
    categories.forEach(cat => {
        const btn = document.createElement('button');
        btn.className = `tab-btn ${cat === currentSelectedCategory ? 'active' : ''}`;
        btn.textContent = cat;
        btn.onclick = () => {
            currentSelectedCategory = cat;
            renderDashboard();
        };
        categoryTabs.appendChild(btn);
    });
    
    const finalTasks = allFetchedTasks.filter(t => currentSelectedCategory === "הכל" || (t.category || "כללי") === currentSelectedCategory);
    
    let total = allFetchedTasks.length;
    let urgentCount = 0;
    allFetchedTasks.forEach(t => { if(t.isUrgent) urgentCount++; });
    
    totalTasksEl.textContent = `סך הכל: ${total}`;
    urgentTasksEl.textContent = `דחופות: ${urgentCount}`;
    
    tasksGrid.innerHTML = '';
    if (finalTasks.length === 0) {
        tasksGrid.innerHTML = `<div style="grid-column: 1/-1; text-align: center; color: var(--text-muted); padding: 3rem; font-size: 1.2rem;">אין משימות בקטגוריה '${currentSelectedCategory}'. איזה כיף! 🎉</div>`;
    } else {
        finalTasks.forEach(t => renderTask(t.id, t));
    }
}

function getStatusBadge(status) {
    switch(status) {
        case 'IN_PROGRESS': return '<span class="badge badge-status-prog"><span class="material-symbols-rounded" style="font-size:14px">hourglass_empty</span> בביצוע</span>';
        case 'DONE': return '<span class="badge badge-status-done"><span class="material-symbols-rounded" style="font-size:14px">check_circle</span> הושלם</span>';
        default: return '<span class="badge badge-status-not"><span class="material-symbols-rounded" style="font-size:14px">pending</span> ממתין</span>';
    }
}

function formatDate(epochDay) {
    if (!epochDay) return 'ללא תאריך';
    const date = new Date(epochDay * 24 * 60 * 60 * 1000);
    return date.toLocaleDateString('he-IL');
}

function renderTask(id, task) {
    const card = document.createElement('div');
    card.className = `task-card animate-fade ${task.isUrgent ? 'urgent' : ''}`;
    
    const canConfigure = isManager || task.createdBy === currentUserName;
    
    const title = task.title || 'ללא כותרת';
    const category = task.category || 'עבודה';
    const desc = task.description || '';
    const createdBy = task.createdBy || 'אנונימי';
    const deadlineStr = formatDate(task.deadline);
    let assignedTo = Array.isArray(task.assignedTo) ? task.assignedTo.join(', ') : (task.assignedTo || '');
    if(!assignedTo) assignedTo = 'לא הוקצה';

    // Actions
    let actionsHtml = `<div class="card-actions">`;
    if (canConfigure || task.isUrgent) {
        actionsHtml += `<button class="icon-btn ${task.isUrgent ? 'urgent' : ''}" title="דחוף" id="btn-urgent-${id}" ${!canConfigure ? 'disabled' : ''}><span class="material-symbols-rounded">warning</span></button>`;
    }
    if (canConfigure) {
        actionsHtml += `<button class="icon-btn" title="ערוך" id="btn-edit-${id}"><span class="material-symbols-rounded">edit</span></button>
                        <button class="icon-btn delete" title="מחק" id="btn-delete-${id}"><span class="material-symbols-rounded">delete</span></button>`;
    }
    actionsHtml += `</div>`;

    card.innerHTML = `
        <div class="task-header">
            <div>
                <h3 class="task-title">
                    ${title}
                    ${task.isPrivate ? '<span class="material-symbols-rounded" style="font-size: 18px; color: gray; vertical-align: middle;" title="משימה פרטית">visibility_off</span>' : ''}
                </h3>
                <span class="task-category">${category}</span>
            </div>
            ${actionsHtml}
        </div>
        <div class="badges">
            <span id="badge-status-${id}" class="clickable-badge" title="לחץ לשינוי סטטוס">${getStatusBadge(task.status)}</span>
            <span class="badge badge-status-not"><span class="material-symbols-rounded" style="font-size:14px">group</span> ${assignedTo}</span>
        </div>
        <p class="task-desc">${desc}</p>
        <div class="task-footer">
            <div><span class="material-symbols-rounded" style="font-size:14px; vertical-align: middle;">account_circle</span> ${createdBy}</div>
            <div><span class="material-symbols-rounded" style="font-size:14px; vertical-align: middle;">calendar_month</span> ${deadlineStr}</div>
        </div>
    `;
    
    tasksGrid.appendChild(card);

    // Listeners
    document.getElementById(`badge-status-${id}`).addEventListener('click', async () => {
        const nextStatus = task.status === 'NOT_STARTED' ? 'IN_PROGRESS' : task.status === 'IN_PROGRESS' ? 'DONE' : 'NOT_STARTED';
        await updateDoc(doc(db, 'tasks', id), { status: nextStatus });
    });

    if (canConfigure) {
        const btnUrgent = document.getElementById(`btn-urgent-${id}`);
        if(btnUrgent) btnUrgent.addEventListener('click', async () => await updateDoc(doc(db, 'tasks', id), { isUrgent: !task.isUrgent }));
        
        document.getElementById(`btn-edit-${id}`).addEventListener('click', () => openModal(id, task));
        
        document.getElementById(`btn-delete-${id}`).addEventListener('click', async () => {
            if (confirm("האם למחוק משימה זו?")) await deleteDoc(doc(db, 'tasks', id));
        });
    }
}

// Modal Form Logic
fabAddTask.addEventListener('click', () => openModal());
closeModalBtn.addEventListener('click', () => { taskModal.style.display = 'none'; });

function openModal(id = null, task = null) {
    modalTitle.textContent = id ? "עריכת משימה" : "יצירת משימה חדשה";
    taskIdInput.value = id || "";
    taskTitleInput.value = task ? task.title : "";
    taskDescInput.value = task ? task.description : "";
    taskCategoryInput.value = task ? task.category : "";
    
    if (task) {
        taskAssignedInput.value = Array.isArray(task.assignedTo) ? task.assignedTo.join(', ') : "";
    } else {
        taskAssignedInput.value = isManager ? "" : currentUserName;
    }
    
    if (task && task.deadline) {
        const d = new Date(task.deadline * 24 * 60 * 60 * 1000);
        taskDeadlineInput.value = d.toISOString().split('T')[0];
    } else {
        taskDeadlineInput.value = "";
    }
    
    taskPrivateInput.checked = task ? (task.isPrivate || false) : false;
    
    taskModal.style.display = 'flex';
}

taskForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const id = taskIdInput.value || crypto.randomUUID();
    
    const assignedArr = taskAssignedInput.value.split(',').map(s => s.trim()).filter(s => s !== "");
    
    let epochDay = null;
    if (taskDeadlineInput.value) {
        const d = new Date(taskDeadlineInput.value);
        epochDay = Math.floor(d.getTime() / (24 * 60 * 60 * 1000));
    }

    const taskData = {
        id: id,
        title: taskTitleInput.value,
        description: taskDescInput.value,
        category: taskCategoryInput.value || "עבודה",
        assignedTo: assignedArr,
        deadline: epochDay,
        createdBy: currentUserName,
        isPrivate: taskPrivateInput.checked
        // Preserve urgent and status if editing
    };

    if (!taskIdInput.value) {
        // New Task
        taskData.status = "NOT_STARTED";
        taskData.isUrgent = false;
    }

    await setDoc(doc(db, 'tasks', id), taskData, { merge: true });
    taskModal.style.display = 'none';
});

package com.gv.app.data.api

import com.gv.app.domain.model.Account
import com.gv.app.domain.model.CreateBodyWeightRequest
import com.gv.app.domain.model.DueSoonSlack
import com.gv.app.domain.model.CreateExerciseRequest
import com.gv.app.domain.model.CreateLiftRequest
import com.gv.app.domain.model.CreateWorkoutRequest
import com.gv.app.domain.model.Exercise
import com.gv.app.domain.model.FitnessOverview
import com.gv.app.domain.model.CreateHabitRequest
import com.gv.app.domain.model.HabitWithLog
import com.gv.app.domain.model.LogHabitRequest
import com.gv.app.domain.model.UpdateHabitRequest
import com.gv.app.domain.model.UpdateExerciseRequest
import com.gv.app.domain.model.BudgetMonth
import com.gv.app.domain.model.CalendarEvent
import com.gv.app.domain.model.CreateEventRequest
import com.gv.app.domain.model.SetBudgetRequest
import com.gv.app.domain.model.UpdateEventRequest
import com.gv.app.domain.model.Category
import com.gv.app.domain.model.CreateAccountRequest
import com.gv.app.domain.model.CreateCategoryRequest
import com.gv.app.domain.model.CreateTransactionRequest
import com.gv.app.domain.model.LightCommandRequest
import com.gv.app.domain.model.LightState
import com.gv.app.domain.model.LightStatesResponse
import com.gv.app.domain.model.LoginRequest
import com.gv.app.domain.model.MergeStatus
import com.gv.app.domain.model.Overview
import com.gv.app.domain.model.OverviewTransaction
import com.gv.app.domain.model.TokenResponse
import com.gv.app.domain.model.Transaction
import com.gv.app.domain.model.TwoFactorRequest
import com.gv.app.domain.model.ActiveTimeEntryResponse
import com.gv.app.domain.model.ActiveTreeNode
import com.gv.app.domain.model.CreateTaskRequest
import com.gv.app.domain.model.CreateTimeEntryRequest
import com.gv.app.domain.model.CreateTodoRequest
import com.gv.app.domain.model.CreateCommitmentRequest
import com.gv.app.domain.model.CreatePlanBlockRequest
import com.gv.app.domain.model.FreeBusyRangeResponse
import com.gv.app.domain.model.PlanBlockResponse
import com.gv.app.domain.model.PlanRangeResponse
import com.gv.app.domain.model.PlanTodayResponse
import com.gv.app.domain.model.RecurringCommitmentResponse
import com.gv.app.domain.model.UpdateCommitmentRequest
import com.gv.app.domain.model.UpdatePlanBlockRequest
import com.gv.app.domain.model.ProjectListItem
import com.gv.app.domain.model.TaskByDueDateResponse
import com.gv.app.domain.model.TaskFullResponse
import com.gv.app.domain.model.TaskResponse
import com.gv.app.domain.model.TimeEntryResponse
import com.gv.app.domain.model.TimeEntrySummaryResponse
import com.gv.app.domain.model.TodoResponse
import com.gv.app.domain.model.UpdateAccountRequest
import com.gv.app.domain.model.UpdateCategoryRequest
import com.gv.app.domain.model.UpdateTaskRequest
import com.gv.app.domain.model.UpdateTimeEntryRequest
import com.gv.app.domain.model.UpdateTodoRequest
import com.gv.app.domain.model.UpdateTransactionRequest
import com.gv.app.domain.model.ConcelloMark
import com.gv.app.domain.model.CreateMarkRequest
import com.gv.app.domain.model.ProjectChildrenResponse
import com.gv.app.domain.model.ProjectDetailResponse
import com.gv.app.domain.model.ProjectResponse
import com.gv.app.domain.model.TaskFastResponse
import com.gv.app.domain.model.UpdateMarkRequest
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @GET("health")
    suspend fun health(): Response<Unit>

    @GET("report")
    suspend fun mergeStatus(): Response<MergeStatus>

    @POST("login")
    suspend fun login(@Body request: LoginRequest): Response<TokenResponse>

    @POST("login/2fa")
    suspend fun login2fa(@Body request: TwoFactorRequest): Response<TokenResponse>

    @GET("finance/overview")
    suspend fun getFinanceOverview(): Response<Overview>

    @GET("finance/accounts")
    suspend fun listAccounts(): Response<List<Account>>

    @POST("finance/accounts")
    suspend fun createAccount(@Body request: CreateAccountRequest): Response<Account>

    @PUT("finance/accounts/{id}")
    suspend fun updateAccount(@Path("id") id: Int, @Body request: UpdateAccountRequest): Response<Account>

    @DELETE("finance/accounts/{id}")
    suspend fun deleteAccount(@Path("id") id: Int): Response<Unit>

    @GET("finance/categories")
    suspend fun listCategories(): Response<List<Category>>

    @POST("finance/categories")
    suspend fun createCategory(@Body request: CreateCategoryRequest): Response<Category>

    @PUT("finance/categories/{id}")
    suspend fun updateCategory(@Path("id") id: Int, @Body request: UpdateCategoryRequest): Response<Category>

    @DELETE("finance/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: Int): Response<Unit>

    @GET("finance/transactions")
    suspend fun listTransactions(@Query("account_id") accountId: Int? = null): Response<List<Transaction>>

    @GET("finance/transactions/{id}")
    suspend fun getTransaction(@Path("id") id: Int): Response<Transaction>

    @POST("finance/transactions")
    suspend fun createTransaction(@Body request: CreateTransactionRequest): Response<Transaction>

    @PUT("finance/transactions/{id}")
    suspend fun updateTransaction(@Path("id") id: Int, @Body request: UpdateTransactionRequest): Response<Transaction>

    @DELETE("finance/transactions/{id}")
    suspend fun deleteTransaction(@Path("id") id: Int): Response<Unit>

    @GET("finance/budgets")
    suspend fun getBudgets(@Query("month") month: String): Response<BudgetMonth>

    @GET("finance/budgets/{categoryId}/transactions")
    suspend fun getBudgetTransactions(
        @Path("categoryId") categoryId: Int,
        @Query("month") month: String,
        @Query("period") period: String,
    ): Response<List<OverviewTransaction>>

    @PUT("finance/budgets/{categoryId}")
    suspend fun setBudget(@Path("categoryId") categoryId: Int, @Body request: SetBudgetRequest): Response<Unit>

    @DELETE("finance/budgets/{categoryId}")
    suspend fun deleteBudget(
        @Path("categoryId") categoryId: Int,
        @Query("month") month: String,
        @Query("scope") scope: String,
        @Query("period") period: String,
    ): Response<Unit>

    // --- Tasks ---

    @GET("tasks/tasks/by-due-date")
    suspend fun getTasksByDueDate(@Query("min_priority") minPriority: Int? = null): Response<List<TaskByDueDateResponse>>

    @GET("tasks/tasks/by-due-date/slack")
    suspend fun getDueSoonSlack(): Response<DueSoonSlack>

    @GET("tasks/tree")
    suspend fun getActiveTree(@Query("min_priority") minPriority: Int? = null): Response<List<ActiveTreeNode>>

    @GET("tasks/tasks/{id}")
    suspend fun getTask(@Path("id") id: Int): Response<TaskFullResponse>

    @GET("tasks/tasks/list-fast")
    suspend fun listTasksFast(): Response<List<TaskFastResponse>>

    @POST("tasks/tasks")
    suspend fun createTask(@Body request: CreateTaskRequest): Response<TaskResponse>

    @PATCH("tasks/tasks/{id}")
    suspend fun updateTask(@Path("id") id: Int, @Body request: UpdateTaskRequest): Response<TaskResponse>

    /**
     * Partial task update that can clear NullableTime fields and replace depends_on/blocks.
     * Body is built with [PatchBody] so explicit JSON nulls survive serialisation.
     */
    @PATCH("tasks/tasks/{id}")
    suspend fun updateTaskBody(@Path("id") id: Int, @Body body: RequestBody): Response<TaskResponse>

    @DELETE("tasks/tasks/{id}")
    suspend fun deleteTask(@Path("id") id: Int): Response<Unit>

    // --- Projects ---

    @GET("tasks/projects")
    suspend fun listProjects(): Response<List<ProjectResponse>>

    @GET("tasks/projects/{id}")
    suspend fun getProject(@Path("id") id: Int): Response<ProjectDetailResponse>

    @GET("tasks/projects/{id}/children")
    suspend fun getProjectChildren(@Path("id") id: Int): Response<ProjectChildrenResponse>

    /** Partial project update (clearable dates). Body built with [PatchBody]. */
    @PATCH("tasks/projects/{id}")
    suspend fun updateProject(@Path("id") id: Int, @Body body: RequestBody): Response<ProjectResponse>

    @DELETE("tasks/projects/{id}")
    suspend fun deleteProject(@Path("id") id: Int): Response<Unit>

    @GET("tasks/projects/list-fast")
    suspend fun listProjectsFast(): Response<List<ProjectListItem>>

    // --- Todos ---

    @POST("tasks/todos")
    suspend fun createTodo(@Body request: CreateTodoRequest): Response<TodoResponse>

    @PATCH("tasks/todos/{id}")
    suspend fun updateTodo(@Path("id") id: Int, @Body request: UpdateTodoRequest): Response<TodoResponse>

    @DELETE("tasks/todos/{id}")
    suspend fun deleteTodo(@Path("id") id: Int): Response<Unit>

    // --- Time entries (timer) ---

    @POST("tasks/time-entries")
    suspend fun createTimeEntry(@Body request: CreateTimeEntryRequest): Response<TimeEntryResponse>

    @PATCH("tasks/time-entries/{id}")
    suspend fun updateTimeEntry(@Path("id") id: Int, @Body request: UpdateTimeEntryRequest): Response<TimeEntryResponse>

    /** Partial time-entry update that can clear finished_at (re-open). Body built with [PatchBody]. */
    @PATCH("tasks/time-entries/{id}")
    suspend fun updateTimeEntryBody(@Path("id") id: Int, @Body body: RequestBody): Response<TimeEntryResponse>

    @DELETE("tasks/time-entries/{id}")
    suspend fun deleteTimeEntry(@Path("id") id: Int): Response<Unit>

    @GET("tasks/time-entries")
    suspend fun listTimeEntries(
        @Query("start_time") startTime: String,
        @Query("end_time") endTime: String? = null,
    ): Response<List<com.gv.app.domain.model.TimeEntryWithTaskResponse>>

    @GET("tasks/time-entries/active")
    suspend fun getActiveTimeEntry(): Response<ActiveTimeEntryResponse>

    @GET("tasks/time-entries/summary")
    suspend fun getTimeEntrySummary(): Response<TimeEntrySummaryResponse>

    // --- Plan ---

    @GET("plan/today")
    suspend fun getPlanToday(): Response<PlanTodayResponse>

    /** Blocks in `[from, to)` (local `YYYY-MM-DD`), for browsing a day other than today. */
    @GET("plan/range")
    suspend fun getPlanRange(
        @Query("from") from: String,
        @Query("to") to: String,
    ): Response<PlanRangeResponse>

    @POST("plan/blocks")
    suspend fun createPlanBlock(@Body request: CreatePlanBlockRequest): Response<PlanBlockResponse>

    @PUT("plan/blocks/{id}")
    suspend fun updatePlanBlock(
        @Path("id") id: Int,
        @Body request: UpdatePlanBlockRequest,
    ): Response<PlanBlockResponse>

    @DELETE("plan/blocks/{id}")
    suspend fun deletePlanBlock(@Path("id") id: Int): Response<Unit>

    /** Every block that has not started yet, today and after. */
    @DELETE("plan/blocks/future")
    suspend fun deleteFuturePlanBlocks(): Response<Unit>

    @GET("plan/commitments")
    suspend fun listCommitments(): Response<List<RecurringCommitmentResponse>>

    @POST("plan/commitments")
    suspend fun createCommitment(@Body request: CreateCommitmentRequest): Response<RecurringCommitmentResponse>

    @PUT("plan/commitments/{id}")
    suspend fun updateCommitment(
        @Path("id") id: Int,
        @Body request: UpdateCommitmentRequest,
    ): Response<RecurringCommitmentResponse>

    @DELETE("plan/commitments/{id}")
    suspend fun deleteCommitment(@Path("id") id: Int): Response<Unit>

    // --- Capacity ---

    /** Per-day capacity / busy / free hours for `[from, to]`; feeds the free-time strip. */
    @GET("capacity/free-busy")
    suspend fun getFreeBusy(
        @Query("from") from: String,
        @Query("to") to: String,
    ): Response<FreeBusyRangeResponse>

    // --- Habits ---

    @GET("habits")
    suspend fun getHabits(@Query("date") date: String): Response<List<HabitWithLog>>

    @POST("habits/log")
    suspend fun logHabit(@Body request: LogHabitRequest): Response<Unit>

    @POST("habits")
    suspend fun createHabit(@Body request: CreateHabitRequest): Response<Unit>

    /** Full replace — see [UpdateHabitRequest]. */
    @PUT("habits/{id}")
    suspend fun updateHabit(@Path("id") id: Int, @Body request: UpdateHabitRequest): Response<Unit>

    @DELETE("habits/{id}")
    suspend fun deleteHabit(@Path("id") id: Int): Response<Unit>

    // --- Fitness ---

    @GET("fitness")
    suspend fun getFitness(): Response<FitnessOverview>

    @POST("fitness/weights")
    suspend fun addBodyWeight(@Body request: CreateBodyWeightRequest): Response<Unit>

    @POST("fitness/workouts")
    suspend fun addWorkout(@Body request: CreateWorkoutRequest): Response<Unit>

    @POST("fitness/exercises")
    suspend fun createExercise(@Body request: CreateExerciseRequest): Response<Exercise>

    @PUT("fitness/exercises/{id}")
    suspend fun updateExercise(@Path("id") id: Int, @Body request: UpdateExerciseRequest): Response<Unit>

    @DELETE("fitness/exercises/{id}")
    suspend fun deleteExercise(@Path("id") id: Int): Response<Unit>

    @POST("fitness/exercises/{id}/lifts")
    suspend fun addLift(@Path("id") id: Int, @Body request: CreateLiftRequest): Response<Unit>

    @DELETE("fitness/lifts/{id}")
    suspend fun deleteLift(@Path("id") id: Int): Response<Unit>

    // --- Rutas (Routes): Galicia municipality visit marks ---

    @GET("rutas/marks")
    suspend fun listMarks(): Response<List<ConcelloMark>>

    @GET("rutas/marks/{id}")
    suspend fun getMark(@Path("id") id: Int): Response<ConcelloMark>

    @POST("rutas/marks")
    suspend fun createMark(@Body request: CreateMarkRequest): Response<ConcelloMark>

    @PUT("rutas/marks/{id}")
    suspend fun updateMark(@Path("id") id: Int, @Body request: UpdateMarkRequest): Response<ConcelloMark>

    @DELETE("rutas/marks/{id}")
    suspend fun deleteMark(@Path("id") id: Int): Response<Unit>

    // --- Domotics lights ---
    // Served by gv-api like everything else; the BLE bridge sits behind it, not in front.

    /** Every configured bulb's state. [force] skips the API's short read cache. */
    @GET("domotics/lights/state")
    suspend fun getLightStates(@Query("force") force: Int? = null): Response<LightStatesResponse>

    @GET("domotics/lights/{id}")
    suspend fun getLightState(
        @Path("id") id: String,
        @Query("force") force: Int? = null,
    ): Response<LightState>

    /** Apply one command; the response is the bulb's resulting state. */
    @POST("domotics/lights/{id}")
    suspend fun sendLightCommand(
        @Path("id") id: String,
        @Body command: LightCommandRequest,
    ): Response<LightState>

    // --- Calendar: events with a name and a time range ---

    /** Events overlapping `[from, to)`. Both bounds are required; a range over two years is refused. */
    @GET("calendar/events")
    suspend fun getCalendarEvents(
        @Query("from") from: String,
        @Query("to") to: String,
    ): Response<List<CalendarEvent>>

    @GET("calendar/events/{id}")
    suspend fun getCalendarEvent(@Path("id") id: Int): Response<CalendarEvent>

    @POST("calendar/events")
    suspend fun createCalendarEvent(@Body request: CreateEventRequest): Response<CalendarEvent>

    @PATCH("calendar/events/{id}")
    suspend fun updateCalendarEvent(
        @Path("id") id: Int,
        @Body request: UpdateEventRequest,
    ): Response<CalendarEvent>

    @DELETE("calendar/events/{id}")
    suspend fun deleteCalendarEvent(@Path("id") id: Int): Response<Unit>
}

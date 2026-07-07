#pragma once

#include <functional>
#include <queue>
#include <vector>
#include <thread>
#include <mutex>
#include <condition_variable>
#include <atomic>
#include <future>

class ThreadPool {
public:
    explicit ThreadPool(size_t threadCount = 0);
    ~ThreadPool();

    template<typename F, typename... Args>
    auto submit(F&& f, Args&&... args) -> std::future<typename std::invoke_result<F, Args...>::type>;

    void waitAll();
    size_t pendingTasks() const;
    size_t activeThreads() const;
    void resize(size_t newCount);
    void shutdown();

private:
    void workerLoop();

    std::vector<std::thread> workers_;
    std::queue<std::function<void()>> tasks_;
    std::mutex queueMutex_;
    std::condition_variable condition_;
    std::condition_variable finished_;
    std::atomic<bool> stop_{false};
    std::atomic<size_t> activeCount_{0};
    std::atomic<size_t> totalTasks_{0};
    std::atomic<size_t> completedTasks_{0};
};

template<typename F, typename... Args>
auto ThreadPool::submit(F&& f, Args&&... args) -> std::future<typename std::invoke_result<F, Args...>::type> {
    using return_type = typename std::invoke_result<F, Args...>::type;
    auto task = std::make_shared<std::packaged_task<return_type()>>(
        std::bind(std::forward<F>(f), std::forward<Args>(args)...)
    );
    std::future<return_type> result = task->get_future();
    {
        std::unique_lock<std::mutex> lock(queueMutex_);
        if (stop_) throw std::runtime_error("submit on stopped ThreadPool");
        tasks_.emplace([task]() { (*task)(); });
        totalTasks_++;
    }
    condition_.notify_one();
    return result;
}

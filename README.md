# CS-471 Course Projects

<img width="130" height="145" alt="capital-university" src="https://github.com/user-attachments/assets/9a940f0b-d3d3-454e-9413-dd7fd88d9f2e" align="right" />

**Faculty of Computing and Artificial Intelligence**
**Capital University** *~(Formerly Helwan University)*

**Course:** Parallel Processing (CS-471)  
**Instructor:** Dr. Ahmed Hesham Moustafa  
**Academic Year:** 2026/2027

<br>


---

## Project Overview

- to be implemented soon

---

## Documentation

- to be implemented soon

---

## Project Structure

```text
src
 ┣ main
 ┃ ┣ java
 ┃ ┃ ┣ edu
 ┃ ┃ ┃ ┗ fcai
 ┃ ┃ ┃ ┃ ┗ parallel
 ┃ ┃ ┃ ┃ ┃ ┗ parallel_merge_sort_fork_join
 ┃ ┃ ┃ ┃ ┃ ┃ ┣ benchmark                   # for bencmarking the algorithms preformance and generating the results
 ┃ ┃ ┃ ┃ ┃ ┃ ┣ contracts                   # the main contracts for the algorithms
 ┃ ┃ ┃ ┃ ┃ ┃ ┣ parallel              # the parallel implementation of the merge sort algorithm using fork/join framework
 ┃ ┃ ┃ ┃ ┃ ┃ ┣ sequential             # the sequential implementation of the merge sort algorithm
 ┃ ┃ ┃ ┃ ┃ ┃ ┣ ui
 ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┣ MergeSorterApplication.java  # the main class for the application
 ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┗ MergeSorterController.java # the controller class for the application
 ┃ ┃ ┃ ┃ ┃ ┃ ┗ Launcher.java # the launcher class for the application
 ┃ ┃ ┗ module-info.java
 ┃ ┗ resources
 ┃ ┃ ┗ edu
 ┃ ┃ ┃ ┗ fcai
 ┃ ┃ ┃ ┃ ┗ parallel
 ┃ ┃ ┃ ┃ ┃ ┗ parallel_merge_sort_fork_join
 ┃ ┃ ┃ ┃ ┃ ┃ ┗ ui # the resources for the ui
 ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┣ main.fxml
 ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┗ styles.css
 ┗ test
 ┃ ┗ java
 ┃ ┃ ┗ edu
 ┃ ┃ ┃ ┗ fcai
 ┃ ┃ ┃ ┃ ┗ parallel
 ┃ ┃ ┃ ┃ ┃ ┗ parallel_merge_sort_fork_join
 ┃ ┃ ┃ ┃ ┃ ┃ ┣ benchmarks   
 ┃ ┃ ┃ ┃ ┃ ┃ ┣ parallel
 ┃ ┃ ┃ ┃ ┃ ┃ ┗ sequential
```

---

## Team Members & Responsibilities

| Name                  | GitHub                                                             | Module |
|-----------------------|--------------------------------------------------------------------|--------|
| Abdelhalim Yasser     | [@abdelhalimyasser](https://github.com/abdelhalimyasser)           | - Core - GUI |
| Ali Samy              | [@AliSamy12](https://github.com/Aly-Sami)                          | - Core - GUI |
| Nour Eldeen Shaban    | [@noureldeenshaaban](https://github.com/noureldeenshaaban)         | - Parallel Module |
| Yousef Mohamed        | [@yousefmass](https://github.com/yousefmass)                       | - Parallel Module |
| Basmalah Ahmed        | [@basmalah-2006](https://github.com/basmalah-2006)                 | - Sequential Module |
| Habiba Moamen         | [@habiba596](https://github.com/habiba596)                         | - Sequential Module |

---

## Getting Started
> Make Sure than you have installed [**JDK 25**](https://download.oracle.com/java/25/archive/jdk-25.0.5.0.3_windows-x64_bin.exe), [**JavaFX**](https://gluonhq.com/products/javafx/) and [**Git**](https://github.com/git-for-windows/git/releases/download/v2.56.1.windows.1/Git-2.56.1-64-bit.exe) on your machine.

1. Clone the repository
```bash
git clone https://github.com/abdelhalimyasser/parallel_merge_sort_fork_join.git
cd parallel_merge_sort_fork_join
```
2. Do your work then
```bash
git add .
git commit -m "add your message's" -m "Co-authored-by: `git config user.name` <`git config user.email`>"
```

3. Push your changes
```bash
git push origin main
```

4. Pull the latest changes for the other members  *do this before starting your work*
```bash
git pull origin main
```

---
<p align="center">
  <strong>FCAI – Capital University ~ (Formerly Helwan University) </strong><br>
  Parallel Processing · CS-471 · Final Project · 2026/2027<br>
</p>

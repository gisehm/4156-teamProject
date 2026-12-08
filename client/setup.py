from setuptools import setup, find_packages

setup(
    name="fitmeals",
    version="1.0.0",
    packages=find_packages(),
    install_requires=["requests>=2.28"],
    entry_points={
        "console_scripts": [
            "fitmeals=mealplanner.cli:main",
        ],
    },
    python_requires=">=3.9",
)
